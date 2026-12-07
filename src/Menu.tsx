import React from 'react';
import { Image, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Navigator, NavigationProps, useVisibleEffect } from 'hybrid-navigation';

import demoTheme from './Theme';
import { DemoSceneStateBadge } from './DemoUI';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

const BRAND_MARK = require('./images/brand_mark.png');
const { colors, radius } = demoTheme;

export default function Menu({ navigator }: NavigationProps<'Menu'>) {
	const inset = useSafeAreaInsets();

	useVisibleEffect(() => {
		console.log('Menu is visible');
		return () => console.log('Menu is invisible');
	});

	async function openFromActiveScene(action: (current: Navigator) => Promise<unknown>) {
		await navigator.closeMenu();
		const current = await Navigator.current();
		if (current) {
			await action(current);
		}
	}

	const quickActions = [
		{
			label: 'Leave guard',
			onPress: () => {
				openFromActiveScene(current => current.push('LeaveGuard'));
			},
		},
		{
			label: 'Landscape',
			onPress: () => {
				openFromActiveScene(current => current.push('Landscape'));
			},
		},
		{
			label: 'Present result',
			onPress: () => {
				openFromActiveScene(current => current.present('Result'));
			},
		},
		{
			label: 'Show modal',
			onPress: () => {
				openFromActiveScene(current => current.showModal('ReactModal'));
			},
		},
	];

	return (
		<View
			style={[
				menuStyles.root,
				{ paddingTop: inset.top + 10, paddingBottom: inset.bottom + 10 },
			]}
		>
			<View style={menuStyles.header}>
				<Image source={BRAND_MARK} style={menuStyles.markImage} />
				<View style={menuStyles.headerText}>
					<Text style={menuStyles.title} numberOfLines={1}>
						Hybrid Navigation
					</Text>
					<View style={menuStyles.subtitleRow}>
						<Text style={menuStyles.subtitle} numberOfLines={1}>
							Example app
						</Text>
						<DemoSceneStateBadge />
					</View>
				</View>
			</View>

			<TouchableOpacity
				activeOpacity={0.72}
				style={menuStyles.primaryAction}
				onPress={() => openFromActiveScene(current => current.switchTab('navigation'))}
				accessibilityRole="button"
				accessibilityLabel="Navigation"
			>
				<Text style={menuStyles.primaryActionText}>Navigation</Text>
			</TouchableOpacity>

			<ScrollView
				style={menuStyles.list}
				contentContainerStyle={menuStyles.listContent}
				showsVerticalScrollIndicator={false}
			>
				<Text style={menuStyles.sectionTitle}>Quick Jump</Text>
				{quickActions.map((item, index) => (
					<TouchableOpacity
						key={item.label}
						activeOpacity={0.68}
						style={[menuStyles.item, index === 0 && menuStyles.itemActive]}
						onPress={item.onPress}
						accessibilityRole="button"
						accessibilityLabel={item.label}
					>
						<Text
							style={[menuStyles.itemText, index === 0 && menuStyles.itemTextActive]}
							numberOfLines={1}
						>
							{item.label}
						</Text>
					</TouchableOpacity>
				))}
			</ScrollView>

			<TouchableOpacity
				activeOpacity={0.72}
				style={menuStyles.footer}
				onPress={() => openFromActiveScene(current => current.switchTab('options'))}
				accessibilityRole="button"
				accessibilityLabel="Options"
			>
				<View style={menuStyles.footerAvatar}>
					<Text style={menuStyles.footerAvatarText}>O</Text>
				</View>
				<View style={menuStyles.footerText}>
					<Text style={menuStyles.footerTitle}>Options</Text>
					<Text style={menuStyles.footerSubtitle}>Appearance & controls</Text>
				</View>
			</TouchableOpacity>
		</View>
	);
}

const menuStyles = StyleSheet.create({
	root: {
		flex: 1,
		backgroundColor: colors.background,
		paddingHorizontal: 12,
	},
	header: {
		minHeight: 44,
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 2,
	},
	markImage: {
		width: 32,
		height: 32,
		borderRadius: 8,
	},
	headerText: {
		flex: 1,
		marginLeft: 10,
	},
	title: {
		color: colors.textStrong,
		fontSize: 15.5,
		fontWeight: '700',
		letterSpacing: -0.2,
	},
	subtitleRow: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		marginTop: 2,
		gap: 6,
	},
	subtitle: {
		flexShrink: 1,
		color: colors.textMuted,
		fontSize: 11.5,
	},
	primaryAction: {
		height: 38,
		borderRadius: radius.md,
		marginTop: 10,
		paddingHorizontal: 12,
		backgroundColor: colors.surface,
		justifyContent: 'center',
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
	},
	primaryActionText: {
		color: colors.text,
		fontSize: 14,
		fontWeight: '600',
	},
	list: {
		flex: 1,
		marginTop: 12,
	},
	listContent: {
		paddingBottom: 12,
		flexGrow: 1,
	},
	sectionTitle: {
		color: colors.textSubtle,
		fontSize: 11,
		fontWeight: '600',
		letterSpacing: 0.6,
		marginBottom: 6,
		paddingHorizontal: 8,
		textTransform: 'uppercase',
	},
	item: {
		height: 38,
		borderRadius: radius.md,
		paddingHorizontal: 10,
		justifyContent: 'center',
		marginBottom: 3,
	},
	itemActive: {
		backgroundColor: colors.primaryMuted,
	},
	itemText: {
		color: colors.textBody,
		fontSize: 13.5,
	},
	itemTextActive: {
		color: colors.primary,
		fontWeight: '600',
	},
	footer: {
		minHeight: 48,
		borderRadius: radius.lg,
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 9,
		backgroundColor: colors.surface,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
	},
	footerAvatar: {
		width: 30,
		height: 30,
		borderRadius: 15,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
	},
	footerAvatarText: {
		color: colors.primary,
		fontSize: 13,
		fontWeight: '700',
	},
	footerText: {
		flex: 1,
		marginLeft: 9,
	},
	footerTitle: {
		color: colors.text,
		fontSize: 13.5,
		fontWeight: '600',
	},
	footerSubtitle: {
		color: colors.textMuted,
		fontSize: 11.5,
		marginTop: 1,
	},
});
