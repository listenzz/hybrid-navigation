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
import { useBackHandler } from '@react-native-community/hooks';
import { NavigationProps, RESULT_OK, useSceneExitHandler } from 'hybrid-navigation';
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
		return true;
	}, [navigator]);

	const handleConfirm = useCallback(() => {
		navigator.closeSelf({
			result: {
				code: RESULT_OK,
				data: { confirmed: true },
			},
		});
	}, [navigator]);

	useBackHandler(handleCancel);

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
		maxWidth: 340,
		backgroundColor: colors.surface,
		borderRadius: 22,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		padding: 20,
		shadowColor: '#0B1220',
		shadowOffset: { width: 0, height: 14 },
		shadowOpacity: 0.16,
		shadowRadius: 28,
		elevation: 12,
	},
	headerRow: {
		flexDirection: 'row',
		alignItems: 'center',
		marginBottom: 14,
	},
	iconShell: {
		width: 44,
		height: 44,
		borderRadius: 14,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
	},
	iconShellDestructive: {
		backgroundColor: colors.dangerSoft,
	},
	icon: {
		width: 20,
		height: 20,
		resizeMode: 'contain',
	},
	title: {
		color: colors.textStrong,
		fontSize: 18,
		fontWeight: '700',
		letterSpacing: -0.3,
	},
	message: {
		color: colors.textMuted,
		fontSize: 14,
		lineHeight: 20,
		marginTop: 6,
	},
	metaRow: {
		flexDirection: 'row',
		flexWrap: 'wrap',
		marginTop: 14,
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
	},
	actions: {
		flexDirection: 'row',
		marginTop: 18,
	},
	button: {
		flex: 1,
		height: 44,
		borderRadius: radius.md,
		alignItems: 'center',
		justifyContent: 'center',
	},
	cancelButton: {
		backgroundColor: colors.surfaceSoft,
		marginRight: 10,
	},
	primaryButton: {
		backgroundColor: colors.primary,
	},
	destructiveButton: {
		backgroundColor: colors.danger,
	},
	cancelButtonText: {
		color: colors.text,
		fontSize: 15,
		fontWeight: '600',
	},
	confirmButtonText: {
		color: colors.surface,
		fontSize: 15,
		fontWeight: '600',
	},
});
