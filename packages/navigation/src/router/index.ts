import { match, MatchFunction } from 'path-to-regexp';
import {
	DispatchResult,
	RouteConfig,
	RouteData,
	RouteGraph,
	RouteHandler,
	RouteInfo,
	RouteInterceptor,
	RouteProcessContext,
} from '../Route';
import { NavigationItem } from '../Options';
import { StackRouteHandler } from './stack';
import { ScreenRouteHandler } from './screen';
import { TabsRouteHandler } from './tabs';
import { DrawerRouteHandler } from './drawer';
import { checkRootSnapshot, pushRouteChain } from './helpers';

import Navigation from '../Navigation';
import type { NavigationSubscription } from '../Navigation';
import { containsScene, findNodeBySceneId, hasLayoutInGraph } from '../routeGraph';
import { getRouteConfigs, getRouteConfigVersion } from '../routeConfigRegistry';

interface IndexType {
	[index: string]: any;
}

interface CompiledRouteData extends RouteData {
	matcher?: MatchFunction<IndexType>;
}

const FORBIDDEN_QUERY_KEYS = new Set(['__proto__', 'constructor', 'prototype']);

function safeDecodeURIComponent(value: string) {
	try {
		return decodeURIComponent(value);
	} catch {
		return value;
	}
}

function safeDecodeQueryComponent(value: string) {
	return safeDecodeURIComponent(value.replace(/\+/g, ' '));
}

function queryParams(queryString: string) {
	return (queryString || '').split('&').reduce((result: IndexType, item: string) => {
		if (item !== '') {
			const separatorIndex = item.indexOf('=');
			const rawKey = separatorIndex >= 0 ? item.slice(0, separatorIndex) : item;
			const rawValue = separatorIndex >= 0 ? item.slice(separatorIndex + 1) : '';
			const key = safeDecodeQueryComponent(rawKey);
			if (key && !FORBIDDEN_QUERY_KEYS.has(key)) {
				result[key] = safeDecodeQueryComponent(rawValue);
			}
		}
		return result;
	}, {});
}

class Router {
	constructor() {
		this.registerRouteHandler('screen', new ScreenRouteHandler());
		this.registerRouteHandler('stack', new StackRouteHandler());
		this.registerRouteHandler('tabs', new TabsRouteHandler());
		this.registerRouteHandler('drawer', new DrawerRouteHandler());
	}

	private handlers = new Map<string, RouteHandler>();
	private requestSeq = 0;
	private openGeneration = 0;

	registerRouteHandler(layout: string, handler: RouteHandler) {
		this.handlers.set(layout, handler);
	}

	private convertConfigToData(moduleName: string, route: RouteConfig): CompiledRouteData {
		const { dependency } = route;
		const normalizedPath = route.path
			? route.path.startsWith('/')
				? route.path
				: '/' + route.path
			: undefined;
		let matcher: MatchFunction<IndexType> | undefined;
		if (normalizedPath) {
			try {
				matcher = match<IndexType>(normalizedPath, {
					decode: safeDecodeURIComponent,
				});
			} catch (error) {
				console.error(
					`[hybrid-navigation] Invalid route path "${route.path}" for module "${moduleName}".`,
					error,
				);
			}
		}
		const mode = route.mode || 'push';
		return { moduleName, mode, path: normalizedPath, matcher, dependency };
	}

	private inflatedRouteConfigVersion = -1;
	private routeDataSet = new Map<string, CompiledRouteData>();

	private inflateRouteData() {
		const currentVersion = getRouteConfigVersion();
		if (this.inflatedRouteConfigVersion === currentVersion) {
			return;
		}
		const nextRouteDataSet = new Map<string, CompiledRouteData>();
		for (const [moduleName, config] of getRouteConfigs()) {
			nextRouteDataSet.set(moduleName, this.convertConfigToData(moduleName, config));
		}
		this.routeDataSet = nextRouteDataSet;
		this.inflatedRouteConfigVersion = currentVersion;
	}

	private interceptors: Array<{ fn: RouteInterceptor }> = [];

	addInterceptor(interceptor: RouteInterceptor): NavigationSubscription {
		const entry = { fn: interceptor };
		this.interceptors.push(entry);
		return {
			remove: () => {
				const index = this.interceptors.indexOf(entry);
				if (index >= 0) {
					this.interceptors.splice(index, 1);
				}
			},
		};
	}

	private async intercept(path: string) {
		for (const { fn } of this.interceptors.slice()) {
			const result = fn(path);
			const intercepted = result instanceof Promise ? await result : result;
			if (intercepted) {
				return true;
			}
		}
		return false;
	}

	private pathToRoute(
		path: string,
		props: object,
		options: NavigationItem,
	): RouteInfo | undefined {
		const withoutHash = path.split('#')[0];
		const queryIndex = withoutHash.indexOf('?');
		const rawPathName = queryIndex >= 0 ? withoutHash.slice(0, queryIndex) : withoutHash;
		const queryString = queryIndex >= 0 ? withoutHash.slice(queryIndex + 1) : '';
		const pathName = rawPathName.startsWith('/') ? rawPathName : '/' + rawPathName;

		for (const data of this.routeDataSet.values()) {
			if (!data.matcher) {
				continue;
			}

			const matched = data.matcher(pathName);
			if (matched) {
				const params = matched.params || {};
				const query = queryParams(queryString);
				return {
					moduleName: data.moduleName,
					props: { ...query, ...params, ...props },
					dependencies: this.routeDependencies(data),
					mode: data.mode,
					options,
				};
			}
		}
	}

	private routeDependencies(routeData: RouteData) {
		const dependencies: string[] = [];
		const visited = new Set<string>([routeData.moduleName]);
		let data: RouteData | undefined = routeData;
		while (data?.dependency) {
			if (visited.has(data.dependency)) {
				break;
			}
			visited.add(data.dependency);
			dependencies.push(data.dependency);
			data = this.routeDataSet.get(data.dependency);
		}
		return dependencies.reverse();
	}

	private async processRoute(
		graph: RouteGraph,
		target: RouteInfo,
		context: RouteProcessContext,
	): Promise<[boolean, DispatchResult]> {
		const handler = this.handlers.get(graph.layout);
		if (!handler) {
			return [false, { ok: false, code: 'invalid_action' }];
		}

		const [consumed, childGraph, result] = await handler.process(graph, target, context);
		if (consumed && childGraph) {
			const check = await checkRootSnapshot(context.rootGeneration, context.isSuperseded);
			if (!check.ok) {
				return [true, check.result];
			}
			const rootLayer = check.snapshot.layers[0];
			const freshChildGraph = rootLayer ? findNodeBySceneId(rootLayer, childGraph.sceneId) : null;
			if (!freshChildGraph) {
				return [
					true,
					{
						ok: false,
						code: 'scene_not_found',
						message: 'Target container disappeared during navigation.',
					},
				];
			}
			return await this.processRoute(freshChildGraph, target, context);
		}
		return [consumed, result ?? { ok: true, code: 'ok' }];
	}

	async open(
		path: string,
		props: IndexType = {},
		options: NavigationItem = {},
	): Promise<DispatchResult> {
		this.inflateRouteData();
		const requestId = ++this.requestSeq;
		if (this.interceptors.length > 0) {
			const intercepted = await this.intercept(path);
			if (intercepted) {
				return { ok: false, code: 'intercepted' };
			}
			if (requestId < this.openGeneration) {
				return {
					ok: false,
					code: 'superseded',
					message: 'Superseded by a newer router.open call.',
				};
			}
			this.inflateRouteData();
		}
		const route = this.pathToRoute(path, props, options);
		if (!route) {
			return {
				ok: false,
				code: 'scene_not_found',
				message: `No route matched path: ${path}`,
			};
		}
		this.openGeneration = requestId;
		return this.performOpen(route, requestId);
	}

	private async performOpen(route: RouteInfo, openToken: number): Promise<DispatchResult> {
		const isSuperseded = () => openToken !== this.openGeneration;
		let snapshot = await Navigation.navigationSnapshot();
		if (isSuperseded()) {
			return {
				ok: false,
				code: 'superseded',
				message: 'Superseded by a newer router.open call.',
			};
		}

		const generation = snapshot.rootGeneration;
		const dismissed = new Set<string>();
		const maxSteps = Math.max(snapshot.layers.length, 12);

		while (snapshot.layers.length > 1) {
			const layer = snapshot.layers[snapshot.layers.length - 1];
			const current = snapshot.currentRoute;
			if (!current || !containsScene(layer, current.sceneId)) {
				return {
					ok: false,
					code: 'scene_not_found',
					message: 'Current scene is not in the top layer.',
				};
			}
			const dismissKey = `${layer.sceneId}:${current.sceneId}`;
			if (dismissed.has(dismissKey) || dismissed.size >= maxSteps) {
				return {
					ok: false,
					code: 'invalid_action',
					message: 'Unable to finish dismissing presented layers.',
				};
			}
			if (layer.mode !== 'modal' && layer.mode !== 'present') {
				return {
					ok: false,
					code: 'invalid_action',
					message: `Unexpected layer mode: ${layer.mode}`,
				};
			}

			dismissed.add(dismissKey);
			const result =
				layer.mode === 'modal'
					? await Navigation.dispatch(current.sceneId, 'close', {
							from: current.moduleName,
						})
					: await Navigation.dispatch(current.sceneId, 'dismiss', {
							from: current.moduleName,
							target: 'self',
						});
			snapshot = await Navigation.navigationSnapshot();
			if (isSuperseded()) {
				return {
					ok: false,
					code: 'superseded',
					message: 'Superseded by a newer router.open call.',
				};
			}
			if (snapshot.rootGeneration !== generation) {
				return {
					ok: false,
					code: 'superseded',
					message: 'Root layout changed during navigation.',
				};
			}
			if (!result.ok) {
				if (result.code === 'scene_not_found') {
					const topLayer = snapshot.layers[snapshot.layers.length - 1];
					if (
						!topLayer ||
						topLayer.sceneId !== layer.sceneId ||
						snapshot.currentRoute?.sceneId !== current.sceneId
					) {
						continue;
					}
				}
				return result;
			}
		}

		const routeGraph = snapshot.layers[0];
		if (!routeGraph) {
			return {
				ok: false,
				code: 'not_ready',
				message: 'Root route graph is missing.',
			};
		}

		const context: RouteProcessContext = {
			rootGeneration: generation,
			isSuperseded,
		};

		const [consumed, routeResult] = await this.processRoute(routeGraph, route, context);
		if (consumed) {
			return routeResult;
		}

		let check = await checkRootSnapshot(generation, isSuperseded);
		if (!check.ok) {
			return check.result;
		}
		let currentRoute = check.snapshot.currentRoute;
		if (!currentRoute) {
			return {
				ok: false,
				code: 'scene_not_found',
				message: 'Unable to resolve current route.',
			};
		}

		if (hasLayoutInGraph(routeGraph, 'drawer')) {
			const closeMenuResult = await Navigation.dispatch(currentRoute.sceneId, 'closeMenu', {
				from: currentRoute.moduleName,
			});
			if (closeMenuResult.code === 'intercepted') {
				return closeMenuResult;
			}
			check = await checkRootSnapshot(generation, isSuperseded);
			if (!check.ok) {
				return check.result;
			}
			currentRoute = check.snapshot.currentRoute;
			if (!currentRoute) {
				return {
					ok: false,
					code: 'scene_not_found',
					message: 'Unable to resolve current route.',
				};
			}
		}

		return await pushRouteChain(
			currentRoute.sceneId,
			currentRoute.moduleName,
			route.dependencies,
			route,
			context,
		);
	}
}

export const router = new Router();

export * from './drawer';
export * from './screen';
export * from './stack';
export * from './tabs';
