import React from 'react';
import { Image, ScrollView, StyleSheet, Text, TouchableOpacity, View } from 'react-native';
import { Navigator, NavigationProps, useVisibleEffect } from 'hybrid-navigation';

import demoTheme from './Theme';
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
			label: 'Leave guard (useBeforeRemove)',
			onPress: () => {
				openFromActiveScene(current => current.push('LeaveGuard'));
			},
		},
		{
			label: 'Landscape orientation',
			onPress: () => {
				openFromActiveScene(current => current.push('Landscape'));
			},
		},
		{
			label: 'Present Result scene',
			onPress: () => {
				openFromActiveScene(current => current.present('Result'));
			},
		},
		{
			label: 'Show bottom modal',
			onPress: () => {
				openFromActiveScene(current => current.showModal('ReactModal'));
			},
		},
	];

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
					<Text style={menuStyles.footerAvatarText}>L</Text>
				</View>
				<View style={menuStyles.footerText}>
					<Text style={menuStyles.footerTitle}>Local demo</Text>
					<Text style={menuStyles.footerSubtitle}>Open Options tab</Text>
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
