import {
	LayoutMode,
	RouteGraph,
	RouteHandler,
	RouteHandleResult,
	RouteInfo,
	RouteProcessContext,
} from '../Route';
import { pushRouteChain, resolveProcessContext } from './helpers';

export interface ScreenGraph extends RouteGraph {
	layout: 'screen';
	sceneId: string;
	mode: LayoutMode;
	moduleName: string;
}

export function isScreenGraph(graph: RouteGraph): graph is ScreenGraph {
	return graph.layout === 'screen';
}

function extractModuleNames(graph: RouteGraph, set: string[]) {
	if (isScreenGraph(graph)) {
		set.push(graph.moduleName);
	} else if (Array.isArray(graph.children)) {
		for (let i = 0; i < graph.children.length; i++) {
			extractModuleNames(graph.children[i], set);
		}
	}
}

export function isTargetLocateIn(graph: RouteGraph, target: RouteInfo) {
	const existings: string[] = [];
	extractModuleNames(graph, existings);
	const { dependencies, moduleName } = target;
	const expectations = [...dependencies, moduleName];
	return expectations.some(name => existings.includes(name));
}

export class ScreenRouteHandler implements RouteHandler {
	async process(
		graph: RouteGraph,
		target: RouteInfo,
		context?: RouteProcessContext,
	): Promise<RouteHandleResult> {
		if (!isScreenGraph(graph)) {
			throw new Error(`${graph} is Not a ScreenGraph`);
		}

		if (graph.moduleName === target.moduleName) {
			return [true, null, { ok: true, code: 'ok' }];
		}

		const depIndex = target.dependencies.lastIndexOf(graph.moduleName);
		if (depIndex >= 0) {
			const resolved = await resolveProcessContext(context);
			if (!resolved.ok) {
				return [true, null, resolved.result];
			}
			const result = await pushRouteChain(
				graph.sceneId,
				graph.moduleName,
				target.dependencies.slice(depIndex + 1),
				target,
				resolved.context,
			);
			return [true, null, result];
		}

		return [false, graph];
	}
}
