import { ScreenGraph, isTargetLocateIn } from './screen';
import { LayoutMode, RouteGraph, RouteHandler, RouteHandleResult, RouteInfo } from '../Route';
import Navigation from '../Navigation';

export interface DrawerGraph extends RouteGraph {
	layout: 'drawer';
	sceneId: string;
	mode: LayoutMode;
	children: [RouteGraph, ScreenGraph];
}

export function isDrawerGraph(graph: RouteGraph): graph is DrawerGraph {
	return graph.layout === 'drawer';
}

export class DrawerRouteHandler implements RouteHandler {
	async process(graph: RouteGraph, target: RouteInfo): Promise<RouteHandleResult> {
		if (!isDrawerGraph(graph)) {
			throw new Error(`${graph} is Not a DrawerGraph`);
		}

		const { children } = graph;

		const { moduleName, sceneId } = children[1];
		if (moduleName === target.moduleName) {
			const res = await Navigation.dispatch(sceneId, 'openMenu');
			return [true, null, res];
		}

		if (isTargetLocateIn(children[0], target)) {
			const result = await Navigation.dispatch(sceneId, 'closeMenu', { from: moduleName });
			if (result.code === 'intercepted') {
				return [true, null, result];
			}
			return [true, children[0]];
		}

		return [false, graph];
	}
}
