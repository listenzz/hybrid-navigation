import type { Navigator } from './Navigator';

const navigators = new Map<string, Navigator>();

function addNavigator(sceneId: string, navigator: Navigator) {
	navigators.set(sceneId, navigator);
}

function removeNavigator(sceneId: string) {
	navigators.delete(sceneId);
}

function getNavigator(sceneId: string) {
	return navigators.get(sceneId);
}

function clearNavigators() {
	navigators.clear();
}

export default {
	addNavigator,
	removeNavigator,
	getNavigator,
	clearNavigators,
};
