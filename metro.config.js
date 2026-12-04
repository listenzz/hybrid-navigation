const {getDefaultConfig, mergeConfig} = require('@react-native/metro-config');
const {createSnapshotViewerMiddleware} = require('./scripts/snapshot-viewer-server.cjs');

/**
 * Metro configuration
 * https://reactnative.dev/docs/metro
 *
 * @type {import('@react-native/metro-config').MetroConfig}
 */
const config = {
	server: {
		port: 8085,
		enhanceMiddleware: createSnapshotViewerMiddleware(),
	},
};

module.exports = mergeConfig(getDefaultConfig(__dirname), config);
