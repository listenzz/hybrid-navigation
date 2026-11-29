import React, { useEffect, useState } from 'react';
import { View, ScrollView } from 'react-native';
import Navigation, {
	NavigationProps,
	ScreenOrientation,
	useNavigator,
	useSceneState,
	useVisibleEffect,
	withNavigationItem,
} from 'hybrid-navigation';
import { SafeAreaView } from 'react-native-safe-area-context';
import styles from './Styles';
import {
	DemoActionRow,
	DemoActionTile,
	DemoHeroCard,
	DemoSection,
	DemoSegmentedControl,
	DemoTileRow,
} from './DemoUI';

export default withNavigationItem({
	statusBarHidden: true,
	backInteractive: false,
	orientation: 'landscape',
	homeIndicatorAutoHiddenIOS: true,
})(Landscape);

const icons = {
	back: require('./images/action_back.png'),
	modal: require('./images/action_modal.png'),
};

function Landscape({ sceneId }: NavigationProps<'Landscape'>) {
	const sceneState = useSceneState();
	const [orientation, setOrientation] = useState<ScreenOrientation>('landscape');

	useEffect(() => {
		console.info(`Page Landscape mounted`);
		return () => {
			console.info(`Page Landscape unmounted`);
		};
	}, []);

	useVisibleEffect(() => {
		console.info(`Page Landscape is visible`);
		return () => console.info(`Page Landscape is invisible`);
	});

	const navigator = useNavigator<'Landscape'>();

	const back = () => {
		navigator.pop();
	};

	const switchOrientation = (next: ScreenOrientation) => {
		setOrientation(next);
		Navigation.updateOptions(sceneId, { orientation: next });
	};

	const showModal = () => {
		navigator.showModal('ReactModal');
	};

	const showPortraitModal = () => {
		navigator.showModal('ReactModal', {}, { orientation: 'portrait' });
	};

	return (
		<SafeAreaView style={styles.screen} edges={['top', 'bottom', 'left', 'right']}>
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow="Orientation coordinator"
						title="Landscape Scene"
						subtitle="Static landscape entry with runtime three-state orientation switching."
						statusLabel={sceneState}
						statusActive={sceneState === 'visible'}
						chips={[{ label: 'Mode', value: orientation }]}
					>
						<DemoSegmentedControl<ScreenOrientation>
							value={orientation}
							onChange={switchOrientation}
							options={[
								{ value: 'portrait', label: 'Portrait' },
								{ value: 'landscape', label: 'Landscape' },
								{ value: 'auto', label: 'Auto' },
							]}
						/>
					</DemoHeroCard>

					<DemoSection title="Modal orientation" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.modal}
								title="Show modal"
								description="Inherit current orientation"
								onPress={showModal}
							/>
							<DemoActionTile
								icon={icons.modal}
								title="Portrait modal"
								description="Override to portrait"
								onPress={showPortraitModal}
							/>
						</DemoTileRow>
					</DemoSection>

					<DemoSection title="Exit">
						<DemoActionRow
							icon={icons.back}
							title="Back"
							description="Return to the previous portrait scene."
							onPress={back}
						/>
					</DemoSection>
				</View>
			</ScrollView>
		</SafeAreaView>
	);
}
