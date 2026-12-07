import React from 'react';
import {
	Image,
	ImageSourcePropType,
	StyleSheet,
	Text,
	TouchableHighlight,
	TouchableOpacity,
	View,
} from 'react-native';

import { useSceneState } from 'hybrid-navigation';
import demoTheme from './Theme';

const { colors, radius } = demoTheme;

interface DemoSectionProps {
	title: string;
	children: React.ReactNode;
	plain?: boolean;
	headerRight?: React.ReactNode;
}

interface DemoActionRowProps {
	title: string;
	description?: string;
	icon: ImageSourcePropType;
	onPress: () => void;
	disabled?: boolean;
	tintColor?: string;
	badge?: string;
	badgeActive?: boolean;
	swatchColor?: string;
	destructive?: boolean;
}

interface DemoActionTileProps {
	title: string;
	description?: string;
	icon: ImageSourcePropType;
	onPress: () => void;
	disabled?: boolean;
	emphasis?: 'default' | 'primary';
	active?: boolean;
	swatchColor?: string;
	badge?: string;
}

interface DemoHeroCardProps {
	eyebrow?: string;
	title: string;
	subtitle?: string;
	chips?: Array<{ label: string; value?: string }>;
	children?: React.ReactNode;
}

interface DemoSegmentedOption<T extends string> {
	value: T;
	label: string;
}

interface DemoSegmentedControlProps<T extends string> {
	options: Array<DemoSegmentedOption<T>>;
	value: T;
	onChange: (value: T) => void;
}

interface DemoNoteProps {
	title: string;
	body?: string;
}

export function DemoSceneStateBadge() {
	const sceneState = useSceneState();
	const active = sceneState === 'visible';

	return (
		<View style={[styles.statusPill, !active && styles.statusPillMuted]}>
			<View
				style={[
					styles.statusDot,
					{
						backgroundColor: active ? colors.accent : colors.iconMuted,
					},
				]}
			/>
			<Text style={[styles.statusPillText, !active && styles.statusPillTextMuted]}>
				{sceneState}
			</Text>
		</View>
	);
}

export function DemoSection({
	title,
	children,
	plain = false,
	headerRight,
}: DemoSectionProps) {
	if (plain) {
		return (
			<View style={styles.section}>
				<View style={styles.sectionHeader}>
					<Text style={styles.sectionTitle}>{title}</Text>
					{headerRight}
				</View>
				<View style={styles.plainBody}>{children}</View>
			</View>
		);
	}

	const rows = React.Children.toArray(children);

	return (
		<View style={styles.section}>
			<View style={styles.sectionHeader}>
				<Text style={styles.sectionTitle}>{title}</Text>
				{headerRight}
			</View>
			<View style={styles.rows}>
				{rows.map((child, index) => (
					<React.Fragment key={index}>
						{child}
						{index < rows.length - 1 ? <View style={styles.separator} /> : null}
					</React.Fragment>
				))}
			</View>
		</View>
	);
}

export function DemoHeroCard({
	eyebrow,
	title,
	subtitle,
	chips,
	children,
}: DemoHeroCardProps) {
	return (
		<View style={styles.heroCard}>
			<View style={styles.heroTopRow}>
				{eyebrow ? <Text style={styles.heroEyebrow}>{eyebrow}</Text> : <View />}
				<DemoSceneStateBadge />
			</View>
			<Text style={styles.heroTitle}>{title}</Text>
			{subtitle ? <Text style={styles.heroSubtitle}>{subtitle}</Text> : null}
			{chips && chips.length > 0 ? (
				<View style={styles.chipRow}>
					{chips.map(chip => (
						<View key={chip.label} style={styles.chip}>
							<Text style={styles.chipLabel}>{chip.label}</Text>
							{chip.value ? (
								<Text style={styles.chipValue} numberOfLines={1}>
									{chip.value}
								</Text>
							) : null}
						</View>
					))}
				</View>
			) : null}
			{children ? <View style={styles.heroChildren}>{children}</View> : null}
		</View>
	);
}

export function DemoTileRow({ children }: { children: React.ReactNode }) {
	const items = React.Children.toArray(children);

	return (
		<View style={styles.tileRow}>
			{items.map((child, index) => (
				<View key={index} style={styles.tileSlot}>
					{child}
				</View>
			))}
		</View>
	);
}

export function DemoActionTile({
	title,
	description,
	icon,
	onPress,
	disabled,
	emphasis = 'default',
	active = false,
	swatchColor,
	badge,
}: DemoActionTileProps) {
	const isPrimaryLayout = emphasis === 'primary';
	const isPrimary = isPrimaryLayout && !disabled;
	const iconTint = isPrimary ? colors.surface : disabled ? colors.iconMuted : colors.primary;

	if (isPrimaryLayout) {
		return (
			<TouchableOpacity
				onPress={onPress}
				disabled={disabled}
				activeOpacity={0.78}
				accessibilityRole="button"
				accessibilityLabel={title}
				style={[
					styles.tile,
					styles.tilePrimaryLayout,
					isPrimary && styles.tilePrimary,
					disabled && styles.tileDisabled,
				]}
			>
				<View
					style={[
						styles.tileIconShell,
						styles.tileIconShellHorizontal,
						isPrimary && styles.tileIconShellPrimary,
						disabled && styles.iconShellDisabled,
					]}
				>
					<Image source={icon} style={[styles.icon, { tintColor: iconTint }]} />
				</View>
				<View style={styles.textBlock}>
					<Text
						style={[
							styles.tileTitle,
							isPrimary && styles.tileTitlePrimary,
							disabled && styles.rowTitleDisabled,
						]}
						numberOfLines={1}
					>
						{title}
					</Text>
					{description ? (
						<Text
							style={[
								styles.tileDescription,
								isPrimary && styles.tileDescriptionPrimary,
							]}
							numberOfLines={1}
						>
							{description}
						</Text>
					) : null}
				</View>
				<Text
					style={[styles.tilePrimaryArrow, !isPrimary && styles.chevronDisabled]}
					importantForAccessibility="no"
					accessibilityElementsHidden
				>
					→
				</Text>
			</TouchableOpacity>
		);
	}

	return (
		<TouchableOpacity
			onPress={onPress}
			disabled={disabled}
			activeOpacity={0.78}
			accessibilityRole="button"
			accessibilityLabel={title}
			style={[
				styles.tile,
				active && styles.tileActive,
				disabled && styles.tileDisabled,
			]}
		>
			<View style={styles.tileHeader}>
				<View
					style={[
						styles.tileIconShell,
						disabled && styles.iconShellDisabled,
					]}
				>
					<Image source={icon} style={[styles.icon, { tintColor: iconTint }]} />
				</View>
				{swatchColor ? (
					<View style={[styles.swatchDot, { backgroundColor: swatchColor }]} />
				) : badge ? (
					<View style={[styles.tileBadge, active && styles.tileBadgeActive]}>
						<Text style={[styles.tileBadgeText, active && styles.tileBadgeTextActive]}>
							{badge}
						</Text>
					</View>
				) : null}
			</View>
			<Text
				style={[styles.tileTitle, disabled && styles.rowTitleDisabled]}
				numberOfLines={1}
			>
				{title}
			</Text>
			{description ? (
				<Text style={styles.tileDescription} numberOfLines={2}>
					{description}
				</Text>
			) : null}
		</TouchableOpacity>
	);
}

export function DemoSegmentedControl<T extends string>({
	options,
	value,
	onChange,
}: DemoSegmentedControlProps<T>) {
	return (
		<View style={styles.segmentedTrack}>
			{options.map(option => {
				const selected = option.value === value;
				return (
					<TouchableOpacity
						key={option.value}
						activeOpacity={0.75}
						onPress={() => onChange(option.value)}
						accessibilityRole="button"
						accessibilityLabel={option.label}
						accessibilityState={{ selected }}
						style={[styles.segmentedItem, selected && styles.segmentedItemSelected]}
					>
						<Text
							style={[styles.segmentedText, selected && styles.segmentedTextSelected]}
							numberOfLines={1}
						>
							{option.label}
						</Text>
					</TouchableOpacity>
				);
			})}
		</View>
	);
}

export function DemoActionRow({
	title,
	description,
	icon,
	onPress,
	disabled,
	tintColor,
	badge,
	badgeActive = false,
	swatchColor,
	destructive = false,
}: DemoActionRowProps) {
	const resolvedTint = disabled
		? colors.iconMuted
		: destructive
		? colors.danger
		: tintColor ?? colors.primary;

	return (
		<TouchableHighlight
			onPress={onPress}
			disabled={disabled}
			underlayColor={colors.rowPressed}
			style={[styles.row, disabled && styles.rowDisabled]}
			accessibilityRole="button"
			accessibilityLabel={title}
		>
			<View style={styles.rowContent}>
				<View
					style={[
						styles.iconShell,
						destructive && styles.iconShellDestructive,
						disabled && styles.iconShellDisabled,
					]}
				>
					<Image source={icon} style={[styles.icon, { tintColor: resolvedTint }]} />
				</View>
				<View style={styles.textBlock}>
					<Text
						style={[
							styles.rowTitle,
							destructive && styles.rowTitleDestructive,
							disabled && styles.rowTitleDisabled,
						]}
						numberOfLines={1}
					>
						{title}
					</Text>
					{description ? (
						<Text style={styles.rowDescription} numberOfLines={2}>
							{description}
						</Text>
					) : null}
				</View>
				{swatchColor ? (
					<View
						style={[
							styles.swatchDot,
							styles.rowSwatchDot,
							{ backgroundColor: swatchColor },
						]}
					/>
				) : null}
				{badge ? (
					<View style={[styles.rowBadge, badgeActive && styles.rowBadgeActive]}>
						<Text
							style={[styles.rowBadgeText, badgeActive && styles.rowBadgeTextActive]}
						>
							{badge}
						</Text>
					</View>
				) : null}
				<Text
					style={[styles.chevron, disabled && styles.chevronDisabled]}
					importantForAccessibility="no"
					accessibilityElementsHidden
				>
					›
				</Text>
			</View>
		</TouchableHighlight>
	);
}

export function DemoNote({ title, body }: DemoNoteProps) {
	return (
		<View style={styles.note}>
			<Text style={styles.noteTitle}>{title}</Text>
			{body ? <Text style={styles.rowDescription}>{body}</Text> : null}
		</View>
	);
}

const styles = StyleSheet.create({
	section: {
		marginBottom: 12,
	},
	plainBody: {
		gap: 8,
	},
	sectionHeader: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		marginBottom: 6,
		paddingHorizontal: 2,
	},
	sectionTitle: {
		color: colors.textSubtle,
		fontSize: 11,
		fontWeight: '600',
		letterSpacing: 0.6,
		textTransform: 'uppercase',
	},
	heroCard: {
		backgroundColor: colors.surface,
		borderRadius: radius.lg,
		borderWidth: 1,
		borderColor: colors.border,
		paddingHorizontal: 13,
		paddingVertical: 11,
		marginBottom: 12,
	},
	heroTopRow: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		marginBottom: 5,
	},
	heroEyebrow: {
		color: colors.primary,
		fontSize: 10.5,
		fontWeight: '700',
		letterSpacing: 0.7,
		textTransform: 'uppercase',
	},
	statusPill: {
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 7,
		paddingVertical: 2.5,
		borderRadius: 999,
		backgroundColor: '#ECFDF5',
	},
	statusPillMuted: {
		backgroundColor: colors.surfaceSoft,
	},
	statusDot: {
		width: 5,
		height: 5,
		borderRadius: 2.5,
		marginRight: 4,
	},
	statusPillText: {
		color: colors.accent,
		fontSize: 11,
		fontWeight: '600',
	},
	statusPillTextMuted: {
		color: colors.textMuted,
	},
	heroTitle: {
		color: colors.textStrong,
		fontSize: 16,
		fontWeight: '700',
		letterSpacing: -0.2,
	},
	heroSubtitle: {
		color: colors.textMuted,
		fontSize: 12.5,
		lineHeight: 16.5,
		marginTop: 2,
	},
	chipRow: {
		flexDirection: 'row',
		flexWrap: 'wrap',
		gap: 6,
		marginTop: 8,
	},
	chip: {
		flexDirection: 'row',
		alignItems: 'center',
		backgroundColor: colors.background,
		borderWidth: 1,
		borderColor: colors.border,
		borderRadius: 6,
		paddingHorizontal: 7,
		paddingVertical: 3,
		maxWidth: '100%',
	},
	chipLabel: {
		color: colors.textSubtle,
		fontSize: 11,
		fontWeight: '600',
	},
	chipValue: {
		color: colors.text,
		fontSize: 11,
		fontWeight: '600',
		marginLeft: 4,
		fontVariant: ['tabular-nums'],
	},
	heroChildren: {
		marginTop: 10,
	},
	tileRow: {
		flexDirection: 'row',
		gap: 8,
	},
	tileSlot: {
		flex: 1,
		minWidth: 0,
	},
	tile: {
		backgroundColor: colors.surface,
		borderRadius: radius.lg,
		borderWidth: 1,
		borderColor: colors.border,
		paddingHorizontal: 11,
		paddingVertical: 9,
		minHeight: 72,
		justifyContent: 'space-between',
	},
	tilePrimaryLayout: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'flex-start',
		minHeight: 54,
		paddingHorizontal: 12,
		paddingVertical: 9,
	},
	tilePrimary: {
		backgroundColor: colors.primary,
		borderColor: colors.primary,
	},
	tileActive: {
		borderColor: colors.primary,
		backgroundColor: colors.surface,
	},
	tileDisabled: {
		opacity: 0.5,
	},
	tileHeader: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		marginBottom: 6,
	},
	tileIconShell: {
		width: 28,
		height: 28,
		borderRadius: radius.sm,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
	},
	tileIconShellHorizontal: {
		marginRight: 10,
	},
	tileIconShellPrimary: {
		backgroundColor: 'rgba(255, 255, 255, 0.2)',
	},
	tilePrimaryArrow: {
		color: 'rgba(255, 255, 255, 0.85)',
		fontSize: 17,
		fontWeight: '600',
		marginLeft: 8,
	},
	tileTitle: {
		color: colors.text,
		fontSize: 13.5,
		fontWeight: '600',
		letterSpacing: -0.1,
	},
	tileTitlePrimary: {
		color: colors.surface,
		fontSize: 14.5,
	},
	tileDescription: {
		color: colors.textMuted,
		fontSize: 11.5,
		lineHeight: 15,
		marginTop: 2,
	},
	tileDescriptionPrimary: {
		color: 'rgba(248, 250, 252, 0.82)',
		marginTop: 1,
	},
	tileBadge: {
		paddingHorizontal: 6,
		paddingVertical: 2,
		borderRadius: 999,
		backgroundColor: colors.surfaceSoft,
	},
	tileBadgeActive: {
		backgroundColor: colors.primaryMuted,
	},
	tileBadgeText: {
		color: colors.textMuted,
		fontSize: 10.5,
		fontWeight: '600',
	},
	tileBadgeTextActive: {
		color: colors.primary,
	},
	swatchDot: {
		width: 12,
		height: 12,
		borderRadius: 6,
		borderWidth: 1.5,
		borderColor: colors.border,
	},
	rowSwatchDot: {
		marginLeft: 8,
		marginRight: 2,
	},
	segmentedTrack: {
		flexDirection: 'row',
		backgroundColor: colors.surfaceSoft,
		borderRadius: radius.md,
		padding: 2.5,
	},
	segmentedItem: {
		flex: 1,
		height: 31,
		borderRadius: 7.5,
		alignItems: 'center',
		justifyContent: 'center',
		paddingHorizontal: 6,
	},
	segmentedItemSelected: {
		backgroundColor: colors.surface,
		borderWidth: 1,
		borderColor: colors.border,
	},
	segmentedText: {
		color: colors.textMuted,
		fontSize: 12.5,
		fontWeight: '600',
	},
	segmentedTextSelected: {
		color: colors.textStrong,
	},
	rows: {
		borderWidth: 1,
		borderColor: colors.border,
		borderRadius: radius.lg,
		backgroundColor: colors.surface,
		overflow: 'hidden',
	},
	row: {
		backgroundColor: colors.surface,
	},
	rowDisabled: {
		opacity: 0.56,
	},
	rowContent: {
		minHeight: 46,
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 12,
		paddingVertical: 8,
	},
	note: {
		paddingHorizontal: 12,
		paddingVertical: 9,
		backgroundColor: colors.surface,
	},
	noteTitle: {
		color: colors.text,
		fontSize: 13.5,
		fontWeight: '600',
		fontVariant: ['tabular-nums'],
	},
	separator: {
		height: StyleSheet.hairlineWidth,
		marginHorizontal: 12,
		backgroundColor: colors.border,
	},
	iconShell: {
		width: 28,
		height: 28,
		borderRadius: radius.sm,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
		marginRight: 10,
	},
	iconShellDestructive: {
		backgroundColor: colors.dangerSoft,
	},
	iconShellDisabled: {
		backgroundColor: colors.surfaceSoft,
	},
	icon: {
		width: 15,
		height: 15,
		resizeMode: 'contain',
	},
	textBlock: {
		flex: 1,
		minWidth: 0,
	},
	rowTitle: {
		color: colors.text,
		fontSize: 13.5,
		fontWeight: '600',
		letterSpacing: -0.1,
	},
	rowTitleDestructive: {
		color: colors.danger,
	},
	rowTitleDisabled: {
		color: colors.disabled,
	},
	rowDescription: {
		color: colors.textMuted,
		fontSize: 11.5,
		lineHeight: 15,
		marginTop: 1.5,
	},
	rowBadge: {
		paddingHorizontal: 7,
		paddingVertical: 2,
		borderRadius: 999,
		backgroundColor: colors.surfaceSoft,
		marginLeft: 6,
	},
	rowBadgeActive: {
		backgroundColor: colors.primaryMuted,
	},
	rowBadgeText: {
		color: colors.textMuted,
		fontSize: 11,
		fontWeight: '600',
	},
	rowBadgeTextActive: {
		color: colors.primary,
	},
	chevron: {
		color: colors.chevron,
		fontSize: 18,
		fontWeight: '500',
		lineHeight: 20,
		marginLeft: 6,
	},
	chevronDisabled: {
		opacity: 0.4,
	},
});
