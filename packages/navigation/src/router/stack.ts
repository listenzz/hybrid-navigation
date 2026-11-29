import { ScreenGraph, isScreenGraph, isTargetLocateIn } from './screen';
import {
	DispatchResult,
	LayoutMode,
	RouteGraph,
	RouteHandler,
	RouteHandleResult,
	RouteInfo,
} from '../Route';
import Navigation from '../Navigation';

export interface StackGraph extends RouteGraph {
	layout: 'stack';
	sceneId: string;
	mode: LayoutMode;
	children: RouteGraph[];
}

export function isStackGraph(graph: RouteGraph): graph is StackGraph {
	return graph.layout === 'stack';
}

export class StackRouteHandler implements RouteHandler {
	async process(graph: RouteGraph, target: RouteInfo): Promise<RouteHandleResult> {
		if (!isStackGraph(graph)) {
			throw new Error(`${graph} is Not a StackGraph`);
		}

		const { children } = graph;

		for (let i = children.length - 1; i > -1; i--) {
			const childGraph = children[i];
			if (isTargetLocateIn(childGraph, target)) {
				if (isScreenGraph(childGraph)) {
					const result = await this.navigateTo(
						childGraph,
						target,
						i === children.length - 1,
					);
					return [true, null, result];
				}

				const popResult = await this.popToIfNeeded(childGraph, i === children.length - 1);
				if (!popResult.ok) {
					return [true, null, popResult];
				}
				return [true, childGraph];
			}
		}

		return [false, graph];
	}

	private async popToIfNeeded(
		childGraph: RouteGraph,
		isLastChildAtStack: boolean,
	): Promise<DispatchResult> {
		if (!isLastChildAtStack) {
			return await Navigation.dispatch(childGraph.sceneId, 'popTo', {
				moduleName: childGraph.sceneId,
			});
		}
		return { ok: true, code: 'ok' };
	}

	private async navigateTo(
		childGraph: ScreenGraph,
		target: RouteInfo,
		isLastChildAtStack: boolean,
	): Promise<DispatchResult> {
		const { moduleName, dependencies, props, options } = target;
		const expectations = [...dependencies, moduleName];
		const index = expectations.findIndex(name => name === childGraph.moduleName);
		const pendings = expectations.slice(index + 1);
		const sceneId = childGraph.sceneId;

		const moduleExisting = pendings.length === 0;

		if (moduleExisting) {
			const hasProps = props && Object.keys(props).length > 0;
			const hasOptions = options && Object.keys(options).length > 0;
			if (!hasProps && !hasOptions) {
				if (!isLastChildAtStack) {
					return await Navigation.dispatch(sceneId, 'popTo', {
						moduleName,
						from: childGraph.moduleName,
						to: moduleName,
					});
				}
				return { ok: true, code: 'ok' };
			} else {
				return await Navigation.dispatch(sceneId, 'redirectTo', {
					moduleName,
					from: childGraph.moduleName,
					to: moduleName,
					props,
					options,
				});
			}
		}

		const popResult = await this.popToIfNeeded(childGraph, isLastChildAtStack);
		if (!popResult.ok) {
			return popResult;
		}
		const finalAction =
			target.mode === 'present'
				? 'present'
				: target.mode === 'modal'
					? 'showModal'
					: 'push';
		let currentSceneId = sceneId;
		let fromModule = childGraph.moduleName;
		let lastResult: DispatchResult = { ok: true, code: 'ok' };
		for (let i = 0; i < pendings.length; i++) {
			const isLast = i === pendings.length - 1;
			const targetModule = isLast ? moduleName : pendings[i];
			lastResult = isLast
				? await Navigation.dispatch(currentSceneId, finalAction, {
						moduleName,
						from: fromModule,
						to: moduleName,
						props,
						options,
					})
				: await Navigation.dispatch(currentSceneId, 'push', {
						moduleName: targetModule,
						from: fromModule,
						to: targetModule,
					});
			if (!lastResult.ok) {
				return lastResult;
			}
			fromModule = targetModule;
			if (!isLast) {
				const current = await Navigation.currentRoute();
				if (current?.sceneId) {
					currentSceneId = current.sceneId;
				}
			}
		}
		return lastResult;
	}
}
