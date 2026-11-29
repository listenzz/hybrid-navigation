import type { RouteConfig } from './Route';

const routeConfigs = new Map<string, RouteConfig>();
let routeConfigVersion = 0;

export function clearRouteConfigs() {
	routeConfigs.clear();
	routeConfigVersion++;
}

export function setRouteConfig(moduleName: string, config: RouteConfig) {
	routeConfigs.set(moduleName, config);
	routeConfigVersion++;
}

export function bumpRouteConfigVersion() {
	routeConfigVersion++;
}

export function getRouteConfigs(): ReadonlyMap<string, RouteConfig> {
	return routeConfigs;
}

export function getRouteConfigVersion(): number {
	return routeConfigVersion;
}
