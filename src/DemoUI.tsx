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

import demoTheme from './Theme';

const { colors, radius } = demoTheme;

interface DemoSectionProps {
	title: string;
	children: React.ReactNode;
	plain?: boolean;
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
	statusLabel?: string;
	statusActive?: boolean;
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

export function DemoSection({ title, children, plain = false }: DemoSectionProps) {
	if (plain) {
		return (
			<View style={styles.section}>
				<Text style={styles.sectionTitle}>{title}</Text>
				{children}
			</View>
		);
	}

	const rows = React.Children.toArray(children);

	return (
		<View style={styles.section}>
			<Text style={styles.sectionTitle}>{title}</Text>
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
	statusLabel,
	statusActive = true,
	chips,
	children,
}: DemoHeroCardProps) {
	return (
		<View style={styles.heroCard}>
			<View style={styles.heroTopRow}>
				{eyebrow ? <Text style={styles.heroEyebrow}>{eyebrow}</Text> : <View />}
				{statusLabel ? (
					<View style={[styles.statusPill, !statusActive && styles.statusPillMuted]}>
						<View
							style={[
								styles.statusDot,
								{
									backgroundColor: statusActive
										? colors.accent
										: colors.iconMuted,
								},
							]}
						/>
						<Text
							style={[
								styles.statusPillText,
								!statusActive && styles.statusPillTextMuted,
							]}
						>
							{statusLabel}
						</Text>
					</View>
				) : null}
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
				<View
					key={index}
					style={[styles.tileSlot, index < items.length - 1 && styles.tileSlotGap]}
				>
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
	const isPrimary = emphasis === 'primary' && !disabled;
	const iconTint = isPrimary
		? colors.surface
		: disabled
		? colors.iconMuted
		: active
		? colors.primary
		: colors.primary;

	return (
		<TouchableOpacity
			onPress={onPress}
			disabled={disabled}
			activeOpacity={0.78}
			accessibilityRole="button"
			accessibilityLabel={title}
			style={[
				styles.tile,
				isPrimary && styles.tilePrimary,
				active && !isPrimary && styles.tileActive,
				disabled && styles.tileDisabled,
			]}
		>
			<View style={styles.tileHeader}>
				<View
					style={[
						styles.tileIconShell,
						isPrimary && styles.tileIconShellPrimary,
						disabled && styles.iconShellDisabled,
					]}
				>
					<Image source={icon} style={[styles.icon, { tintColor: iconTint }]} />
				</View>
				{swatchColor ? (
					<View style={[styles.swatchDot, { backgroundColor: swatchColor }]} />
				) : badge ? (
					<View
						style={[
							styles.tileBadge,
							isPrimary && styles.tileBadgePrimary,
							active && !isPrimary && styles.tileBadgeActive,
						]}
					>
						<Text
							style={[
								styles.tileBadgeText,
								isPrimary && styles.tileBadgeTextPrimary,
								active && !isPrimary && styles.tileBadgeTextActive,
							]}
						>
							{badge}
						</Text>
					</View>
				) : isPrimary ? (
					<Text
						style={styles.tilePrimaryArrow}
						importantForAccessibility="no"
						accessibilityElementsHidden
					>
						→
					</Text>
				) : null}
			</View>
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
					style={[styles.tileDescription, isPrimary && styles.tileDescriptionPrimary]}
					numberOfLines={2}
				>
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
					<View style={[styles.swatchDot, { backgroundColor: swatchColor }]} />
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
		marginBottom: 18,
	},
	sectionTitle: {
		color: colors.textSubtle,
		fontSize: 11.5,
		fontWeight: '600',
		letterSpacing: 0.7,
		marginBottom: 8,
		paddingHorizontal: 4,
		textTransform: 'uppercase',
	},
	heroCard: {
		backgroundColor: colors.surface,
		borderRadius: radius.lg,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		padding: 16,
		marginBottom: 18,
	},
	heroTopRow: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		marginBottom: 8,
	},
	heroEyebrow: {
		color: colors.primary,
		fontSize: 11,
		fontWeight: '700',
		letterSpacing: 0.8,
		textTransform: 'uppercase',
	},
	statusPill: {
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 9,
		paddingVertical: 4,
		borderRadius: 999,
		backgroundColor: '#ECFDF5',
	},
	statusPillMuted: {
		backgroundColor: colors.surfaceSoft,
	},
	statusDot: {
		width: 6,
		height: 6,
		borderRadius: 3,
		marginRight: 5,
	},
	statusPillText: {
		color: colors.accent,
		fontSize: 11.5,
		fontWeight: '600',
	},
	statusPillTextMuted: {
		color: colors.textMuted,
	},
	heroTitle: {
		color: colors.textStrong,
		fontSize: 18,
		fontWeight: '700',
		letterSpacing: -0.3,
	},
	heroSubtitle: {
		color: colors.textMuted,
		fontSize: 13,
		lineHeight: 18,
		marginTop: 4,
	},
	chipRow: {
		flexDirection: 'row',
		flexWrap: 'wrap',
		marginTop: 12,
	},
	chip: {
		flexDirection: 'row',
		alignItems: 'center',
		backgroundColor: colors.background,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		borderRadius: 8,
		paddingHorizontal: 9,
		paddingVertical: 5,
		marginRight: 8,
		marginBottom: 4,
		maxWidth: '100%',
	},
	chipLabel: {
		color: colors.textSubtle,
		fontSize: 11.5,
		fontWeight: '600',
	},
	chipValue: {
		color: colors.text,
		fontSize: 11.5,
		fontWeight: '600',
		marginLeft: 5,
		fontVariant: ['tabular-nums'],
	},
	heroChildren: {
		marginTop: 14,
	},
	tileRow: {
		flexDirection: 'row',
		marginBottom: 10,
	},
	tileSlot: {
		flex: 1,
		minWidth: 0,
	},
	tileSlotGap: {
		marginRight: 10,
	},
	tile: {
		backgroundColor: colors.surface,
		borderRadius: radius.lg,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		padding: 14,
		minHeight: 104,
		justifyContent: 'space-between',
	},
	tilePrimary: {
		backgroundColor: colors.primary,
		borderColor: colors.primary,
		minHeight: 86,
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
		marginBottom: 12,
	},
	tileIconShell: {
		width: 34,
		height: 34,
		borderRadius: radius.sm,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
	},
	tileIconShellPrimary: {
		backgroundColor: 'rgba(255, 255, 255, 0.2)',
	},
	tilePrimaryArrow: {
		color: 'rgba(255, 255, 255, 0.85)',
		fontSize: 18,
		fontWeight: '600',
	},
	tileTitle: {
		color: colors.text,
		fontSize: 14.5,
		fontWeight: '600',
		letterSpacing: -0.1,
	},
	tileTitlePrimary: {
		color: colors.surface,
		fontSize: 15.5,
	},
	tileDescription: {
		color: colors.textMuted,
		fontSize: 12,
		lineHeight: 16,
		marginTop: 3,
	},
	tileDescriptionPrimary: {
		color: 'rgba(248, 250, 252, 0.82)',
	},
	tileBadge: {
		paddingHorizontal: 8,
		paddingVertical: 3,
		borderRadius: 999,
		backgroundColor: colors.surfaceSoft,
	},
	tileBadgePrimary: {
		backgroundColor: 'rgba(255, 255, 255, 0.2)',
	},
	tileBadgeActive: {
		backgroundColor: colors.primaryMuted,
	},
	tileBadgeText: {
		color: colors.textMuted,
		fontSize: 11,
		fontWeight: '600',
	},
	tileBadgeTextPrimary: {
		color: colors.surface,
	},
	tileBadgeTextActive: {
		color: colors.primary,
	},
	swatchDot: {
		width: 14,
		height: 14,
		borderRadius: 7,
		borderWidth: 1.5,
		borderColor: colors.border,
		marginRight: 6,
	},
	segmentedTrack: {
		flexDirection: 'row',
		backgroundColor: colors.surfaceSoft,
		borderRadius: radius.md,
		padding: 3,
	},
	segmentedItem: {
		flex: 1,
		height: 36,
		borderRadius: 9,
		alignItems: 'center',
		justifyContent: 'center',
		paddingHorizontal: 8,
	},
	segmentedItemSelected: {
		backgroundColor: colors.surface,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
	},
	segmentedText: {
		color: colors.textMuted,
		fontSize: 13,
		fontWeight: '600',
	},
	segmentedTextSelected: {
		color: colors.textStrong,
	},
	rows: {
		borderWidth: StyleSheet.hairlineWidth,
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
		minHeight: 56,
		flexDirection: 'row',
		alignItems: 'center',
		paddingHorizontal: 14,
		paddingVertical: 10,
	},
	note: {
		paddingHorizontal: 14,
		paddingVertical: 12,
		backgroundColor: colors.surface,
	},
	noteTitle: {
		color: colors.text,
		fontSize: 14,
		fontWeight: '600',
		fontVariant: ['tabular-nums'],
	},
	separator: {
		height: StyleSheet.hairlineWidth,
		marginHorizontal: 14,
		backgroundColor: colors.border,
	},
	iconShell: {
		width: 34,
		height: 34,
		borderRadius: radius.sm,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
		marginRight: 12,
	},
	iconShellDestructive: {
		backgroundColor: colors.dangerSoft,
	},
	iconShellDisabled: {
		backgroundColor: colors.surfaceSoft,
	},
	icon: {
		width: 18,
		height: 18,
		resizeMode: 'contain',
	},
	textBlock: {
		flex: 1,
		minWidth: 0,
	},
	rowTitle: {
		color: colors.text,
		fontSize: 14.5,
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
		fontSize: 12,
		lineHeight: 16.5,
		marginTop: 2,
	},
	rowBadge: {
		paddingHorizontal: 8,
		paddingVertical: 3,
		borderRadius: 999,
		backgroundColor: colors.surfaceSoft,
		marginLeft: 8,
	},
	rowBadgeActive: {
		backgroundColor: colors.primaryMuted,
	},
	rowBadgeText: {
		color: colors.textMuted,
		fontSize: 11.5,
		fontWeight: '600',
	},
	rowBadgeTextActive: {
		color: colors.primary,
	},
	chevron: {
		color: colors.chevron,
		fontSize: 20,
		fontWeight: '500',
		lineHeight: 22,
		marginLeft: 8,
	},
	chevronDisabled: {
		opacity: 0.4,
	},
});
