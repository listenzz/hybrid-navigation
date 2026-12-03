import React, { useEffect, useCallback, useRef, ComponentType } from 'react';
import {
	StyleSheet,
	Animated,
	Easing,
	Dimensions,
	View,
	TouchableWithoutFeedback,
} from 'react-native';
import { useLayout, useBackHandler } from '@react-native-community/hooks';
import { NavigationProps, useSceneExitHandler } from 'hybrid-navigation';
import { SafeAreaView } from 'react-native-safe-area-context';
import demoTheme from './Theme';

export default function withBottomModal({
	cancelable = true,
	backdropColor = demoTheme.colors.backdrop,
	safeAreaColor = demoTheme.colors.surface,
	navigationBarColor = demoTheme.colors.surface,
} = {}) {
	return function (WrappedComponent: ComponentType<any>) {
		function BottomModal(props: NavigationProps, ref: React.Ref<ComponentType<any>>) {
			const animationProgress = useRef(new Animated.Value(0));
			const hasEntered = useRef(false);
			const { onLayout, height } = useLayout();

			useSceneExitHandler({
				onExit: () =>
					new Promise<void>((resolve, reject) => {
						animationProgress.current.stopAnimation();
						Animated.timing(animationProgress.current, {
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
					animationProgress.current.stopAnimation();
					Animated.timing(animationProgress.current, {
						toValue: 1,
						duration: 180,
						easing: Easing.out(Easing.cubic),
						useNativeDriver: true,
					}).start();
				},
			});

			useEffect(() => {
				if (height !== 0 && !hasEntered.current) {
					hasEntered.current = true;
					Animated.timing(animationProgress.current, {
						toValue: 1,
						duration: 260,
						easing: Easing.out(Easing.cubic),
						useNativeDriver: true,
					}).start();
				}
			}, [height]);

			const handleCancel = useCallback(() => {
				if (cancelable) {
					props.navigator.closeSelf();
				}
				return true;
			}, [props.navigator]);

			useBackHandler(handleCancel);

			const translateY = animationProgress.current.interpolate({
				inputRange: [0, 1],
				outputRange: [height || Dimensions.get('screen').height, 0],
			});

			return (
				<View style={styles.container}>
					<TouchableWithoutFeedback onPress={handleCancel}>
						<Animated.View
							style={[
								styles.backdrop,
								{
									backgroundColor: backdropColor,
									opacity: animationProgress.current,
								},
							]}
						/>
					</TouchableWithoutFeedback>

					<Animated.View
						onLayout={onLayout}
						style={[styles.sheet, { transform: [{ translateY }] }]}
					>
						<WrappedComponent {...props} ref={ref} />
						<SafeAreaView
							edges={['bottom']}
							style={{ backgroundColor: safeAreaColor }}
						/>
					</Animated.View>
				</View>
			);
		}

		const FC = React.forwardRef<ComponentType<any>, NavigationProps>(BottomModal);
		const name = WrappedComponent.displayName || WrappedComponent.name;
		FC.displayName = `withBottomModal(${name})`;

		const navigationItem = (WrappedComponent as any).navigationItem || {};
		if (!navigationItem.navigationBarColorAndroid) {
			navigationItem.navigationBarColorAndroid = navigationBarColor;
		}
		(FC as any).navigationItem = navigationItem;

		return FC;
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
