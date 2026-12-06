import { isTargetLocateIn } from './screen';
import { LayoutMode, RouteGraph, RouteHandler, RouteHandleResult, RouteInfo } from '../Route';
import Navigation from '../Navigation';

export interface TabsGraph extends RouteGraph {
	layout: 'tabs';
	sceneId: string;
	selectedIndex: number;
	tabKeys?: Array<string | null>;
	mode: LayoutMode;
	children: RouteGraph[];
}

export function isTabsGraph(graph: RouteGraph): graph is TabsGraph {
	return graph.layout === 'tabs';
}

export class TabsRouteHandler implements RouteHandler {
	async process(graph: RouteGraph, target: RouteInfo): Promise<RouteHandleResult> {
		if (!isTabsGraph(graph)) {
			throw new Error(`${graph} is NOT a TabsGraph`);
		}

		const { children, selectedIndex } = graph;
		if (!Array.isArray(children) || children.length === 0) {
			return [false, graph];
		}

		for (let i = 0; i < children.length; i++) {
			if (isTargetLocateIn(children[i], target)) {
				if (selectedIndex !== i) {
					const dispatchSceneId = children[selectedIndex]?.sceneId ?? graph.sceneId;
					const result = await Navigation.dispatch(
						dispatchSceneId,
						'switchTab',
						{
							from: selectedIndex,
							to: i,
							popToRoot: true,
						},
					);
					if (!result.ok) {
						return [true, null, result];
					}
				}
				return [true, children[i]];
			}
		}

		return [false, graph];
	}
}
