import { pathToRegexp, match, MatchFunction } from 'path-to-regexp';
import {
	DispatchResult,
	RouteConfig,
	RouteData,
	RouteGraph,
	RouteHandler,
	RouteInfo,
	RouteInterceptor,
} from '../Route';
import { NavigationItem } from '../Options';
import { StackRouteHandler } from './stack';
import { ScreenRouteHandler } from './screen';
import { TabsRouteHandler } from './tabs';
import { DrawerRouteHandler } from './drawer';

import Navigation from '../Navigation';
import type { NavigationSubscription } from '../Navigation';
import { getRouteConfigs, getRouteConfigVersion } from '../routeConfigRegistry';

interface IndexType {
	[index: string]: any;
}

interface CompiledRouteData extends RouteData {
	matcher?: MatchFunction<IndexType>;
}

function safeDecodeURIComponent(value: string) {
	try {
		return decodeURIComponent(value);
	} catch {
		return value;
	}
}

function queryParams(queryString: string) {
	return (queryString || '').split('&').reduce((result: IndexType, item: string) => {
		if (item !== '') {
			const nextResult = result || {};
			const separatorIndex = item.indexOf('=');
			const rawKey = separatorIndex >= 0 ? item.slice(0, separatorIndex) : item;
			const rawValue = separatorIndex >= 0 ? item.slice(separatorIndex + 1) : '';
			const key = safeDecodeURIComponent(rawKey);
			if (key) {
				nextResult[key] = safeDecodeURIComponent(rawValue);
			}
			return nextResult;
		}
		return result;
	}, {});
}

function containsScene(node: RouteGraph, sceneId: string): boolean {
	return node.sceneId === sceneId || !!node.children?.some(child => containsScene(child, sceneId));
}

class Router {
	constructor() {
		this.registerRouteHandler('screen', new ScreenRouteHandler());
		this.registerRouteHandler('stack', new StackRouteHandler());
		this.registerRouteHandler('tabs', new TabsRouteHandler());
		this.registerRouteHandler('drawer', new DrawerRouteHandler());
	}

	private handlers = new Map<string, RouteHandler>();
	private openQueue: Promise<unknown> = Promise.resolve();

	registerRouteHandler(layout: string, handler: RouteHandler) {
		this.handlers.set(layout, handler);
	}

	private convertConfigToData(moduleName: string, route: RouteConfig): CompiledRouteData {
		let { path, dependency, mode } = route;
		let regexp: RegExp | undefined;
		let matcher: MatchFunction<IndexType> | undefined;
		if (path) {
			if (!path.startsWith('/')) {
				path = '/' + path;
				route.path = path;
			}
			regexp = pathToRegexp(path).regexp;
			matcher = match<IndexType>(path, {
				decode: safeDecodeURIComponent,
			});
		}
		mode = mode || 'push';
		return { moduleName, mode, path, regexp, matcher, dependency };
	}

	private inflatedRouteConfigVersion = -1;
	private routeDataSet = new Map<string, CompiledRouteData>();

	private inflateRouteData() {
		const currentVersion = getRouteConfigVersion();
		if (this.inflatedRouteConfigVersion === currentVersion) {
			return;
		}
		this.inflatedRouteConfigVersion = currentVersion;
		this.routeDataSet.clear();
		const routeConfigs = getRouteConfigs();
		for (const [moduleName, config] of routeConfigs) {
			const data = this.convertConfigToData(moduleName, config);
			this.routeDataSet.set(moduleName, data);
		}
	}

	private interceptors: RouteInterceptor[] = [];

	addInterceptor(interceptor: RouteInterceptor): NavigationSubscription {
		this.interceptors.push(interceptor);
		return {
			remove: () => this.removeInterceptor(interceptor),
		};
	}

	removeInterceptor(interceptor: RouteInterceptor) {
		this.interceptors = this.interceptors.filter(item => item !== interceptor);
	}

	private async intercept(path: string) {
		for (const interceptor of this.interceptors.slice()) {
			const result = interceptor(path);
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
				const moduleName = data.moduleName;
				const params = matched.params || {};
				const query = queryParams(queryString);
				const mergedProps = { ...query, ...params, ...props };
				const dependencies = this.routeDependencies(data);
				const mode = data.mode;
				return { moduleName, props: mergedProps, dependencies, mode, options };
			}
		}
	}

	private routeDependencies(routeData: RouteData) {
		const dependencies: string[] = [];
		const visited = new Set<string>([routeData.moduleName]);
		let data: RouteData | undefined = routeData;
		while (data && data.dependency) {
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
	): Promise<[boolean, DispatchResult]> {
		const handler = this.handlers.get(graph.layout);
		if (!handler) {
			return [false, { ok: false, code: 'invalid_action' }];
		}

		const [consumed, childGraph, result] = await handler.process(graph, target);
		if (consumed && childGraph) {
			return await this.processRoute(childGraph, target);
		}
		return [consumed, result ?? { ok: true, code: 'ok' }];
	}

	open(
		path: string,
		props: IndexType = {},
		options: NavigationItem = {},
	): Promise<DispatchResult> {
		const task = this.openQueue.then(
			() => this.performOpen(path, props, options),
			() => this.performOpen(path, props, options),
		);
		this.openQueue = task.then(
			() => undefined,
			() => undefined,
		);
		return task;
	}

	private hasDrawerLayout(graph: RouteGraph): boolean {
		if (graph.layout === 'drawer') {
			return true;
		}
		if (!graph.children) {
			return false;
		}
		return graph.children.some(child => this.hasDrawerLayout(child));
	}

	private async performOpen(
		path: string,
		props: IndexType,
		options: NavigationItem,
	): Promise<DispatchResult> {
		this.inflateRouteData();

		const intercepted = await this.intercept(path);
		if (intercepted) {
			return { ok: false, code: 'intercepted' };
		}

		const route = this.pathToRoute(path, props, options);
		if (!route) {
			return {
				ok: false,
				code: 'scene_not_found',
				message: `No route matched path: ${path}`,
			};
		}

		let snapshot = await Navigation.navigationSnapshot();
		const generation = snapshot.rootGeneration;
		const dismissed = new Set<string>();
		const maxSteps = Math.max(snapshot.layers.length, 12);

		while (snapshot.layers.length > 1) {
			const layer = snapshot.layers[snapshot.layers.length - 1];
			const current = snapshot.currentRoute;
			if (!current || !containsScene(layer, current.sceneId)) {
				return { ok: false, code: 'scene_not_found', message: 'Current scene is not in the top layer.' };
			}
			if (dismissed.has(layer.sceneId) || dismissed.size >= maxSteps) {
				return { ok: false, code: 'invalid_action', message: 'Unable to finish dismissing presented layers.' };
			}
			if (layer.mode !== 'modal' && layer.mode !== 'present') {
				return { ok: false, code: 'invalid_action', message: `Unexpected layer mode: ${layer.mode}` };
			}

			dismissed.add(layer.sceneId);
			const action = layer.mode === 'modal' ? 'hideModal' : 'dismiss';
			const result = await Navigation.dispatch(current.sceneId, action, {
				from: current.moduleName,
				target: 'self',
			});
			snapshot = await Navigation.navigationSnapshot();
			if (snapshot.rootGeneration !== generation) {
				return { ok: false, code: 'superseded', message: 'Root layout changed during navigation.' };
			}
			if (!result.ok) return result;
		}

		const routeGraph = snapshot.layers[0];
		if (!routeGraph) {
			return {
				ok: false,
				code: 'not_ready',
				message: 'Root route graph is missing.',
			};
		}

		const [consumed, routeResult] = await this.processRoute(routeGraph, route);
		if (consumed) {
			return routeResult;
		}

		snapshot = await Navigation.navigationSnapshot();
		if (snapshot.rootGeneration !== generation) {
			return { ok: false, code: 'superseded', message: 'Root layout changed during navigation.' };
		}
		if (snapshot.layers.length > 1) {
			return { ok: false, code: 'covered', message: 'A new layer was presented during navigation.' };
		}
		const currentRoute = snapshot.currentRoute;
		if (!currentRoute) {
			return {
				ok: false,
				code: 'scene_not_found',
				message: 'Unable to resolve current route.',
			};
		}

		const { sceneId, moduleName: from } = currentRoute;
		if (this.hasDrawerLayout(routeGraph)) {
			const closeMenuResult = await Navigation.dispatch(sceneId, 'closeMenu', { from });
			if (closeMenuResult.code === 'intercepted') {
				return closeMenuResult;
			}
		}

		const { moduleName, mode: routeMode, props: initialProps } = route;
		let action = 'push';
		if (routeMode === 'present') {
			action = 'present';
		} else if (routeMode === 'modal') {
			action = 'showModal';
		}

		return await Navigation.dispatch(sceneId, action, {
			moduleName,
			props: initialProps,
			options: route.options,
			from,
			to: moduleName,
		});
	}
}

export const router = new Router();

export * from './drawer';
export * from './screen';
export * from './stack';
export * from './tabs';
