import React, { useCallback, useEffect, useRef } from 'react';
import {
	Animated,
	Easing,
	Image,
	Pressable,
	StyleSheet,
	Text,
	TouchableOpacity,
	View,
} from 'react-native';
import { NavigationProps, RESULT_OK, useSceneExitHandler } from 'hybrid-navigation';
import { DemoSceneStateBadge } from './DemoUI';
import demoTheme from './Theme';

const { colors, radius } = demoTheme;
const LOCK_ICON = require('./images/action_lock.png');

function ConfirmModal({
	navigator,
	title,
	message,
	action,
	source,
	confirmText = 'Confirm',
	cancelText = 'Cancel',
	destructive = false,
}: NavigationProps<'ConfirmModal'>) {
	const progress = useRef(new Animated.Value(0)).current;

	useEffect(() => {
		Animated.timing(progress, {
			toValue: 1,
			duration: 210,
			easing: Easing.out(Easing.cubic),
			useNativeDriver: true,
		}).start();
	}, [progress]);

	useSceneExitHandler({
		onExit: () =>
			new Promise<void>((resolve, reject) => {
				progress.stopAnimation();
				Animated.timing(progress, {
					toValue: 0,
					duration: 160,
					easing: Easing.in(Easing.cubic),
					useNativeDriver: true,
				}).start(({ finished }) => {
					if (finished) {
						resolve();
					} else {
						reject(new Error('Confirm modal exit animation was interrupted.'));
					}
				});
			}),
		onRestore: () => {
			progress.stopAnimation();
			Animated.timing(progress, {
				toValue: 1,
				duration: 160,
				easing: Easing.out(Easing.cubic),
				useNativeDriver: true,
			}).start();
		},
	});

	const handleCancel = useCallback(() => {
		navigator.closeSelf();
	}, [navigator]);

	const handleConfirm = useCallback(() => {
		navigator.closeSelf({
			result: {
				code: RESULT_OK,
				data: { confirmed: true },
			},
		});
	}, [navigator]);

	const cardScale = progress.interpolate({
		inputRange: [0, 1],
		outputRange: [0.94, 1],
	});
	const cardTranslateY = progress.interpolate({
		inputRange: [0, 1],
		outputRange: [12, 0],
	});

	const metaItems = [
		...(action ? [{ label: 'Action', value: action }] : []),
		...(source ? [{ label: 'Source', value: source }] : []),
	];

	return (
		<View style={styles.root}>
			<Animated.View style={[styles.backdrop, { opacity: progress }]}>
				<Pressable
					style={StyleSheet.absoluteFill}
					onPress={handleCancel}
					accessibilityRole="button"
					accessibilityLabel={cancelText}
				/>
			</Animated.View>

			<Animated.View
				style={[
					styles.card,
					{
						opacity: progress,
						transform: [{ translateY: cardTranslateY }, { scale: cardScale }],
					},
				]}
			>
				<View style={styles.headerRow}>
					<View style={[styles.iconShell, destructive && styles.iconShellDestructive]}>
						<Image
							source={LOCK_ICON}
							style={[
								styles.icon,
								{ tintColor: destructive ? colors.danger : colors.primary },
							]}
						/>
					</View>
					<DemoSceneStateBadge />
				</View>

				<Text style={styles.title}>{title}</Text>
				<Text style={styles.message}>{message}</Text>

				{metaItems.length > 0 ? (
					<View style={styles.metaRow}>
						{metaItems.map(item => (
							<View key={item.label} style={styles.chip}>
								<Text style={styles.chipLabel}>{item.label}</Text>
								<Text style={styles.chipValue}>{item.value}</Text>
							</View>
						))}
					</View>
				) : null}

				<View style={styles.actions}>
					<TouchableOpacity
						activeOpacity={0.78}
						onPress={handleCancel}
						style={[styles.button, styles.cancelButton]}
						accessibilityRole="button"
						accessibilityLabel={cancelText}
					>
						<Text style={styles.cancelButtonText}>{cancelText}</Text>
					</TouchableOpacity>
					<TouchableOpacity
						activeOpacity={0.82}
						onPress={handleConfirm}
						style={[
							styles.button,
							destructive ? styles.destructiveButton : styles.primaryButton,
						]}
						accessibilityRole="button"
						accessibilityLabel={confirmText}
					>
						<Text style={styles.confirmButtonText}>{confirmText}</Text>
					</TouchableOpacity>
				</View>
			</Animated.View>
		</View>
	);
}

export default ConfirmModal;

const styles = StyleSheet.create({
	root: {
		flex: 1,
		justifyContent: 'center',
		alignItems: 'center',
		paddingHorizontal: 24,
	},
	backdrop: {
		position: 'absolute',
		top: 0,
		right: 0,
		bottom: 0,
		left: 0,
		backgroundColor: colors.backdrop,
	},
	card: {
		width: '100%',
		maxWidth: 332,
		backgroundColor: colors.surface,
		borderRadius: 18,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		padding: 16,
		shadowColor: '#0B1220',
		shadowOffset: { width: 0, height: 14 },
		shadowOpacity: 0.16,
		shadowRadius: 28,
		elevation: 12,
	},
	headerRow: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		marginBottom: 10,
	},
	iconShell: {
		width: 36,
		height: 36,
		borderRadius: 10,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
	},
	iconShellDestructive: {
		backgroundColor: colors.dangerSoft,
	},
	icon: {
		width: 17,
		height: 17,
		resizeMode: 'contain',
	},
	title: {
		color: colors.textStrong,
		fontSize: 16.5,
		fontWeight: '700',
		letterSpacing: -0.2,
	},
	message: {
		color: colors.textMuted,
		fontSize: 13,
		lineHeight: 18.5,
		marginTop: 4,
	},
	metaRow: {
		flexDirection: 'row',
		flexWrap: 'wrap',
		gap: 6,
		marginTop: 10,
	},
	chip: {
		flexDirection: 'row',
		alignItems: 'center',
		backgroundColor: colors.background,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		borderRadius: 6,
		paddingHorizontal: 7,
		paddingVertical: 3,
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
	},
	actions: {
		flexDirection: 'row',
		gap: 8,
		marginTop: 14,
	},
	button: {
		flex: 1,
		height: 40,
		borderRadius: radius.md,
		alignItems: 'center',
		justifyContent: 'center',
	},
	cancelButton: {
		backgroundColor: colors.surfaceSoft,
	},
	primaryButton: {
		backgroundColor: colors.primary,
	},
	destructiveButton: {
		backgroundColor: colors.danger,
	},
	cancelButtonText: {
		color: colors.text,
		fontSize: 14,
		fontWeight: '600',
	},
	confirmButtonText: {
		color: colors.surface,
		fontSize: 14,
		fontWeight: '600',
	},
});
