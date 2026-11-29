import React from 'react';
import { Image, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { NavigationProps, useVisibleEffect } from 'hybrid-navigation';

import demoTheme from './Theme';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

const conversations = [
	'Drawer reveal interaction',
	'Native stack rotation checks',
	'Safe area status bar polish',
	'Hybrid tab navigation',
	'Deep link route graph',
	'Modal result handoff',
];

const BRAND_MARK = require('./images/brand_mark.png');
const { colors, radius } = demoTheme;

export default function Menu({ navigator }: NavigationProps) {
	const inset = useSafeAreaInsets();

	useVisibleEffect(() => {
		console.log('Menu is visible');
		return () => console.log('Menu is invisible');
	});

	return (
		<View
			style={[
				menuStyles.root,
				{ paddingTop: inset.top + 14, paddingBottom: inset.bottom + 14 },
			]}
		>
			<View style={menuStyles.header}>
				<Image source={BRAND_MARK} style={menuStyles.markImage} />
				<View style={menuStyles.headerText}>
					<Text style={menuStyles.title}>Hybrid</Text>
					<Text style={menuStyles.subtitle}>Navigation demo</Text>
				</View>
			</View>

			<TouchableOpacity
				activeOpacity={0.72}
				style={menuStyles.primaryAction}
				onPress={() => navigator.closeMenu()}
				accessibilityRole="button"
				accessibilityLabel="New thread"
			>
				<Text style={menuStyles.primaryActionText}>New thread</Text>
			</TouchableOpacity>

			<ScrollView
				style={menuStyles.list}
				contentContainerStyle={menuStyles.listContent}
				showsVerticalScrollIndicator={false}
			>
				<Text style={menuStyles.sectionTitle}>Today</Text>
				{conversations.map((item, index) => (
					<TouchableOpacity
						key={item}
						activeOpacity={0.68}
						style={[menuStyles.item, index === 0 && menuStyles.itemActive]}
						onPress={() => navigator.closeMenu()}
						accessibilityRole="button"
						accessibilityLabel={item}
					>
						<Text
							style={[menuStyles.itemText, index === 0 && menuStyles.itemTextActive]}
							numberOfLines={1}
						>
							{item}
						</Text>
					</TouchableOpacity>
				))}
			</ScrollView>

			<TouchableOpacity
				activeOpacity={0.72}
				style={menuStyles.footer}
				onPress={() => navigator.closeMenu()}
				accessibilityRole="button"
				accessibilityLabel="Settings"
			>
				<View style={menuStyles.footerAvatar}>
					<Text style={menuStyles.footerAvatarText}>L</Text>
				</View>
				<View style={menuStyles.footerText}>
					<Text style={menuStyles.footerTitle}>Local demo</Text>
					<Text style={menuStyles.footerSubtitle}>Settings</Text>
				</View>
			</TouchableOpacity>
		</View>
	);
}

const menuStyles = StyleSheet.create({
	root: {
		flex: 1,
		backgroundColor: colors.background,
		paddingHorizontal: 14,
	},
	header: {
		minHeight: 52,
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 2,
	},
	markImage: {
		width: 38,
		height: 38,
		borderRadius: 10,
	},
	headerText: {
		flex: 1,
		marginLeft: 12,
	},
	title: {
		color: colors.textStrong,
		fontSize: 17,
		fontWeight: '700',
		letterSpacing: -0.2,
	},
	subtitle: {
		color: colors.textMuted,
		fontSize: 12,
		marginTop: 1,
	},
	primaryAction: {
		height: 42,
		borderRadius: radius.md,
		marginTop: 14,
		paddingHorizontal: 14,
		backgroundColor: colors.surface,
		justifyContent: 'center',
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
	},
	primaryActionText: {
		color: colors.text,
		fontSize: 15,
		fontWeight: '600',
	},
	list: {
		flex: 1,
		marginTop: 18,
	},
	listContent: {
		paddingBottom: 18,
		flexGrow: 1,
	},
	sectionTitle: {
		color: colors.textSubtle,
		fontSize: 11.5,
		fontWeight: '600',
		letterSpacing: 0.6,
		marginBottom: 8,
		paddingHorizontal: 10,
		textTransform: 'uppercase',
	},
	item: {
		height: 42,
		borderRadius: radius.md,
		paddingHorizontal: 12,
		justifyContent: 'center',
		marginBottom: 4,
	},
	itemActive: {
		backgroundColor: colors.primaryMuted,
	},
	itemText: {
		color: colors.textBody,
		fontSize: 14.5,
	},
	itemTextActive: {
		color: colors.primary,
		fontWeight: '600',
	},
	footer: {
		minHeight: 56,
		borderRadius: radius.lg,
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 10,
		backgroundColor: colors.surface,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
	},
	footerAvatar: {
		width: 34,
		height: 34,
		borderRadius: 17,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
	},
	footerAvatarText: {
		color: colors.primary,
		fontSize: 14,
		fontWeight: '700',
	},
	footerText: {
		flex: 1,
		marginLeft: 10,
	},
	footerTitle: {
		color: colors.text,
		fontSize: 14,
		fontWeight: '600',
	},
	footerSubtitle: {
		color: colors.textMuted,
		fontSize: 12,
		marginTop: 1,
	},
});
