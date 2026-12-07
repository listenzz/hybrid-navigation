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
		paddingHorizontal: 12,
		paddingTop: 10,
		paddingBottom: 14,
	},

	scrollContent: {
		flexGrow: 1,
	},

	result: {
		paddingHorizontal: 10,
		paddingVertical: 7,
		borderRadius: radius.md,
		borderLeftWidth: 3,
		borderLeftColor: colors.primary,
		backgroundColor: colors.primaryMuted,
		color: colors.text,
		fontSize: 12.5,
		fontWeight: '500',
		lineHeight: 17,
	},

	resultError: {
		borderLeftColor: colors.danger,
		backgroundColor: colors.dangerSoft,
		color: colors.danger,
	},

	input: {
		minHeight: 38,
		paddingHorizontal: 12,
		paddingVertical: 0,
		color: colors.text,
		fontSize: 14,
	},

	inputPanel: {
		backgroundColor: colors.surface,
		padding: 10,
	},

	inputFrame: {
		minHeight: 40,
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
});
