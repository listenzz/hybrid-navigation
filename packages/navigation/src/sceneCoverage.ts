import type { RouteGraph } from './Route';

export function isSceneCoveredInLayers(
	layers: RouteGraph[],
	sceneId: string,
	purpose: 'visual' | 'close',
): boolean {
	// Siblings overlap in presentation layers and stacks. Only visual queries also consider tabs.
	function find(nodes: RouteGraph[], frontIndex?: number): boolean | undefined {
		for (const [index, node] of nodes.entries()) {
			const coveredBySibling = frontIndex !== undefined && index !== frontIndex;
			if (node.sceneId === sceneId) return coveredBySibling;
			if (!node.children?.length) continue;

			let frontChild: number | undefined;
			if (node.layout === 'stack') {
				frontChild = node.children.length - 1;
			} else if (purpose === 'visual' && node.layout === 'tabs') {
				if ('selectedIndex' in node && typeof node.selectedIndex === 'number') {
					frontChild = node.selectedIndex;
				}
			}

			const nested = find(node.children, frontChild);
			if (nested !== undefined) return coveredBySibling || nested;
		}
	}

	return find(layers, layers.length - 1) ?? false;
}
