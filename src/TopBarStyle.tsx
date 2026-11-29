import React, { useState, useEffect } from 'react';
import { View, ScrollView } from 'react-native';
import Navigation, {
	BarStyleLightContent,
	BarStyleDarkContent,
	NavigationOption,
	withNavigationItem,
	NavigationProps,
} from 'hybrid-navigation';
import styles from './Styles';
import TopBar from './TopBar';
import demoTheme from './Theme';
import {
	DemoActionTile,
	DemoHeroCard,
	DemoSection,
	DemoSegmentedControl,
	DemoTileRow,
} from './DemoUI';

export default withNavigationItem({
	statusBarStyle: BarStyleLightContent,
})(TopBarStyle);

const icons = {
	push: require('./images/action_push.png'),
	modal: require('./images/action_modal.png'),
};

type BarMode = 'light' | 'dark';

function TopBarStyle({ navigator, sceneId }: NavigationProps) {
	const [options, setOptions] = useState<NavigationOption>();

	useEffect(() => {
		if (options) {
			Navigation.updateOptions(sceneId, options);
		}
	}, [options, sceneId]);

	const darkContent = options?.statusBarStyle === BarStyleDarkContent;
	const barMode: BarMode = darkContent ? 'dark' : 'light';

	function handleModeChange(mode: BarMode) {
		if (mode === 'dark') {
			setOptions({
				statusBarStyle: BarStyleDarkContent,
				screenBackgroundColor: demoTheme.colors.surfaceSoft,
			});
		} else {
			setOptions({
				statusBarStyle: BarStyleLightContent,
				screenBackgroundColor: demoTheme.colors.background,
			});
		}
	}

	function topBarStyle() {
		navigator.push('TopBarStyle');
	}

	async function showModal() {
		await navigator.showModal('ReactModal');
	}

	return (
		<View style={styles.screen}>
			<TopBar
				title="StatusBar Style"
				navigator={navigator}
				backgroundColor={darkContent ? demoTheme.colors.surface : demoTheme.colors.dark}
				titleColor={darkContent ? demoTheme.colors.text : demoTheme.colors.textOnDark}
				tintColor={darkContent ? demoTheme.colors.primary : demoTheme.colors.textOnDark}
				shadowHidden={!darkContent}
			/>
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow="Status bar appearance"
						title={darkContent ? 'Dark Content' : 'Light Content'}
						subtitle="Switch system status bar foreground and matching top bar surface. Android below 6.0 always uses light content."
						statusLabel={darkContent ? 'Light bar' : 'Dark bar'}
						statusActive={!darkContent}
					>
						<DemoSegmentedControl<BarMode>
							value={barMode}
							onChange={handleModeChange}
							options={[
								{ value: 'light', label: 'Light content' },
								{ value: 'dark', label: 'Dark content' },
							]}
						/>
					</DemoHeroCard>

					<DemoSection title="Try with transitions" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.push}
								title="Push TopBarStyle"
								description="Stack another style demo"
								onPress={topBarStyle}
							/>
							<DemoActionTile
								icon={icons.modal}
								title="Show modal"
								description="Test over current bar"
								onPress={showModal}
							/>
						</DemoTileRow>
					</DemoSection>
				</View>
			</ScrollView>
		</View>
	);
}
