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
		marginBottom: 10,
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
});
