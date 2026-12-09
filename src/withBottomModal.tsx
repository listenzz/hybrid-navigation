import React, { useEffect, useCallback, useMemo, useRef, useState, ComponentType } from 'react';
import {
	StyleSheet,
	Animated,
	Easing,
	Dimensions,
	LayoutChangeEvent,
	Pressable,
	View,
} from 'react-native';
import { NavigationProps, useBeforeRemove, useSceneExitHandler } from 'hybrid-navigation';
import { SafeAreaView } from 'react-native-safe-area-context';
import demoTheme from './Theme';

export interface BottomModalOptions {
	cancelable?: boolean;
	backdropColor?: string;
	safeAreaColor?: string;
}

export default function withBottomModal({
	cancelable = true,
	backdropColor = demoTheme.colors.backdrop,
	safeAreaColor = demoTheme.colors.surface,
}: BottomModalOptions = {}) {
	return function <P extends NavigationProps<any>>(WrappedComponent: ComponentType<P>) {
		function BottomModal(props: P) {
			const animationProgress = useRef(new Animated.Value(0)).current;
			const hasEntered = useRef(false);
			const [sheetHeight, setSheetHeight] = useState(0);

			useSceneExitHandler({
				onExit: () =>
					new Promise<void>((resolve, reject) => {
						hasEntered.current = true;
						animationProgress.stopAnimation();
						Animated.timing(animationProgress, {
							toValue: 0,
							duration: 220,
							easing: Easing.in(Easing.cubic),
							useNativeDriver: true,
						}).start(({ finished }) => {
							if (finished) {
								resolve();
							} else {
								reject(new Error('Bottom modal exit animation was interrupted.'));
							}
						});
					}),
				onRestore: () => {
					hasEntered.current = true;
					animationProgress.stopAnimation();
					Animated.timing(animationProgress, {
						toValue: 1,
						duration: 180,
						easing: Easing.out(Easing.cubic),
						useNativeDriver: true,
					}).start();
				},
			});

			useEffect(() => {
				if (sheetHeight > 0 && !hasEntered.current) {
					hasEntered.current = true;
					Animated.timing(animationProgress, {
						toValue: 1,
						duration: 260,
						easing: Easing.out(Easing.cubic),
						useNativeDriver: true,
					}).start();
				}
			}, [animationProgress, sheetHeight]);

			useBeforeRemove(!cancelable, () => {}, { actions: ['back'] });

			const handleLayout = useCallback((event: LayoutChangeEvent) => {
				const nextHeight = event.nativeEvent.layout.height;
				if (nextHeight > 0) {
					setSheetHeight(prev => (prev === nextHeight ? prev : nextHeight));
				}
			}, []);

			const handleCancel = useCallback(() => {
				if (cancelable) {
					props.navigator.closeSelf();
				}
			}, [props.navigator]);

			const translateY = useMemo(
				() =>
					animationProgress.interpolate({
						inputRange: [0, 1],
						outputRange: [sheetHeight || Dimensions.get('screen').height, 0],
					}),
				[animationProgress, sheetHeight],
			);

			return (
				<View style={styles.container}>
					<Animated.View
						style={[
							styles.backdrop,
							{
								backgroundColor: backdropColor,
								opacity: animationProgress,
							},
						]}
					>
						<Pressable
							style={StyleSheet.absoluteFill}
							onPress={cancelable ? handleCancel : undefined}
							accessible={cancelable}
							accessibilityRole={cancelable ? 'button' : undefined}
							accessibilityLabel={cancelable ? 'Close modal' : undefined}
						/>
					</Animated.View>

					<Animated.View
						onLayout={handleLayout}
						style={[styles.sheet, { transform: [{ translateY }] }]}
					>
						<WrappedComponent {...props} />
						<SafeAreaView
							edges={['bottom']}
							style={{ backgroundColor: safeAreaColor }}
						/>
					</Animated.View>
				</View>
			);
		}

		const name = WrappedComponent.displayName || WrappedComponent.name || 'Component';
		BottomModal.displayName = `withBottomModal(${name})`;

		return BottomModal;
	};
}

const styles = StyleSheet.create({
	container: {
		flex: 1,
		justifyContent: 'flex-end',
	},
	backdrop: {
		position: 'absolute',
		top: 0,
		right: 0,
		bottom: 0,
		left: 0,
	},
	sheet: {
		width: '100%',
	},
});
