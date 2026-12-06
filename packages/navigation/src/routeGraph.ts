import type { RouteGraph } from './Route';

export function containsScene(graph: RouteGraph, sceneId: string): boolean {
	return graph.sceneId === sceneId || Boolean(graph.children?.some(child => containsScene(child, sceneId)));
}

export function findNodeBySceneId(graph: RouteGraph, sceneId: string): RouteGraph | null {
	if (graph.sceneId === sceneId) {
		return graph;
	}
	for (const child of graph.children ?? []) {
		const found = findNodeBySceneId(child, sceneId);
		if (found) {
			return found;
		}
	}
	return null;
}

export function hasLayoutInGraph(graph: RouteGraph, layout: string): boolean {
	return graph.layout === layout || Boolean(graph.children?.some(child => hasLayoutInGraph(child, layout)));
}

export function isSceneCoveredInLayers(layers: RouteGraph[], sceneId: string): boolean {
	function find(nodes: RouteGraph[], frontIndex?: number): boolean | undefined {
		for (const [index, node] of nodes.entries()) {
			const coveredBySibling = frontIndex !== undefined && index !== frontIndex;
			if (node.sceneId === sceneId) return coveredBySibling;
			if (!node.children?.length) continue;

			let frontChild: number | undefined;
			if (node.layout === 'stack') {
				frontChild = node.children.length - 1;
			} else if (node.layout === 'tabs') {
				if ('selectedIndex' in node && typeof (node as any).selectedIndex === 'number') {
					frontChild = (node as any).selectedIndex;
				}
			} else if (node.layout === 'drawer') {
				if ('menuOpened' in node && typeof (node as any).menuOpened === 'boolean') {
					frontChild = (node as any).menuOpened ? 1 : 0;
				}
			}

			const nested = find(node.children, frontChild);
			if (nested !== undefined) return coveredBySibling || nested;
		}
	}

	return find(layers, layers.length - 1) === true;
}
