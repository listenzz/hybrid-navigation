import { StyleSheet } from 'react-native';

import demoTheme from './Theme';

const { colors, radius } = demoTheme;

export default StyleSheet.create({
	screen: {
		flex: 1,
		backgroundColor: colors.background,
	},

	container: {
		flex: 1,
		justifyContent: 'flex-start',
		alignItems: 'stretch',
		backgroundColor: colors.background,
		paddingHorizontal: 16,
		paddingTop: 16,
		paddingBottom: 24,
	},

	scrollContent: {
		flexGrow: 1,
	},

	result: {
		marginBottom: 16,
		paddingHorizontal: 12,
		paddingVertical: 10,
		borderRadius: radius.md,
		borderLeftWidth: 3,
		borderLeftColor: colors.primary,
		backgroundColor: colors.primaryMuted,
		color: colors.text,
		fontSize: 13,
		fontWeight: '500',
		lineHeight: 18,
	},

	resultError: {
		borderLeftColor: colors.danger,
		backgroundColor: colors.dangerSoft,
		color: colors.danger,
	},

	input: {
		minHeight: 46,
		paddingHorizontal: 14,
		paddingVertical: 0,
		color: colors.text,
		fontSize: 15,
	},

	inputPanel: {
		backgroundColor: colors.surface,
		padding: 12,
	},

	inputFrame: {
		minHeight: 48,
		justifyContent: 'center',
		borderRadius: radius.md,
		borderWidth: 1,
		borderColor: colors.border,
		backgroundColor: colors.background,
	},

	inputFrameFocused: {
		borderColor: colors.primary,
		backgroundColor: colors.surface,
	},

	input2: {
		flex: 1,
		height: 42,
		paddingHorizontal: 10,
		paddingVertical: 0,
		color: colors.text,
		fontSize: 14,
	},

	bottomInputFrame: {
		minHeight: 44,
		flexDirection: 'row',
		alignItems: 'center',
		marginTop: 2,
		marginHorizontal: 16,
		paddingHorizontal: 12,
		borderRadius: radius.md,
		borderWidth: 1,
		borderColor: 'transparent',
		backgroundColor: colors.surfaceSoft,
	},

	bottomInputFrameFocused: {
		borderColor: colors.primary,
		backgroundColor: colors.surface,
	},

	bottomInputMarker: {
		width: 6,
		height: 6,
		borderRadius: 3,
		backgroundColor: colors.iconMuted,
	},

	bottomInputMarkerFocused: {
		backgroundColor: colors.primary,
	},

	keyboard: {
		position: 'absolute',
		left: 0,
		right: 0,
		bottom: 0,
		paddingTop: 8,
		borderTopWidth: StyleSheet.hairlineWidth,
		borderTopColor: colors.border,
		backgroundColor: colors.surface,
	},

	keyboardFocused: {
		paddingTop: 32,
	},
});
