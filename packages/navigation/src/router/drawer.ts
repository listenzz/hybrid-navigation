import { isScreenGraph, isTargetLocateIn } from './screen';
import { LayoutMode, RouteGraph, RouteHandler, RouteHandleResult, RouteInfo } from '../Route';
import Navigation from '../Navigation';

export interface DrawerGraph extends RouteGraph {
	layout: 'drawer';
	sceneId: string;
	mode: LayoutMode;
	menuOpened?: boolean;
	children: [RouteGraph, RouteGraph];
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
		if (!Array.isArray(children)) {
			return [false, graph];
		}
		const [content, menu] = children;

		if (menu && isTargetLocateIn(menu, target)) {
			const res = await Navigation.dispatch(graph.sceneId, 'openMenu');
			if (!res.ok) {
				return [true, null, res];
			}
			if (isScreenGraph(menu) && menu.moduleName === target.moduleName) {
				return [true, null, res];
			}
			return [true, menu];
		}

		if (content && isTargetLocateIn(content, target)) {
			const from = isScreenGraph(menu) ? menu.moduleName : undefined;
			const result = await Navigation.dispatch(graph.sceneId, 'closeMenu', { from });
			if (!result.ok) {
				return [true, null, result];
			}
			return [true, content];
		}

		return [false, graph];
	}
}
