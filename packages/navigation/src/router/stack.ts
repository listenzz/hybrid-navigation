import { ScreenGraph, isScreenGraph, isTargetLocateIn } from './screen';
import { checkRootSnapshot, pushRouteChain, resolveProcessContext } from './helpers';
import {
	DispatchResult,
	LayoutMode,
	RouteGraph,
	RouteHandler,
	RouteHandleResult,
	RouteInfo,
	RouteProcessContext,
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
	async process(
		graph: RouteGraph,
		target: RouteInfo,
		context?: RouteProcessContext,
	): Promise<RouteHandleResult> {
		if (!isStackGraph(graph)) {
			throw new Error(`${graph} is Not a StackGraph`);
		}

		const { children } = graph;

		for (let i = children.length - 1; i > -1; i--) {
			const childGraph = children[i];
			if (isTargetLocateIn(childGraph, target)) {
				const isTop = i === children.length - 1;
				if (isScreenGraph(childGraph)) {
					const result = await this.navigateTo(childGraph, target, isTop, context);
					return [true, null, result];
				}

				const popResult = await this.popToIfNeeded(childGraph, isTop);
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
		context?: RouteProcessContext,
	): Promise<DispatchResult> {
		const { moduleName, dependencies, props, options } = target;
		const expectations = [...dependencies, moduleName];
		const index = expectations.findIndex(name => name === childGraph.moduleName);
		const pendings = expectations.slice(index + 1);
		const sceneId = childGraph.sceneId;

		if (pendings.length === 0) {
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
			}
			return await Navigation.dispatch(sceneId, 'redirectTo', {
				moduleName,
				from: childGraph.moduleName,
				to: moduleName,
				props,
				options,
			});
		}

		const resolved = await resolveProcessContext(context);
		if (!resolved.ok) {
			return resolved.result;
		}
		const resolvedContext = resolved.context;

		const popResult = await this.popToIfNeeded(childGraph, isLastChildAtStack);
		if (!popResult.ok) {
			return popResult;
		}
		if (!isLastChildAtStack) {
			const check = await checkRootSnapshot(
				resolvedContext.rootGeneration,
				resolvedContext.isSuperseded,
			);
			if (!check.ok) {
				return check.result;
			}
		}

		return await pushRouteChain(
			sceneId,
			childGraph.moduleName,
			pendings.slice(0, -1),
			target,
			resolvedContext,
		);
	}
}
