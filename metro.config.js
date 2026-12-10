const {getDefaultConfig, mergeConfig} = require('@react-native/metro-config');
const {createSnapshotViewerMiddleware} = require('./scripts/snapshot-viewer-server.cjs');

/**
 * Metro configuration
 * https://reactnative.dev/docs/metro
 *
 * @type {import('@react-native/metro-config').MetroConfig}
 */
const envPort = Number.parseInt(process.env.RCT_METRO_PORT || '', 10);

const config = {
	server: {
		...(Number.isInteger(envPort) && envPort > 0 ? {port: envPort} : {}),
		enhanceMiddleware: createSnapshotViewerMiddleware(),
	},
};

module.exports = mergeConfig(getDefaultConfig(__dirname), config);
