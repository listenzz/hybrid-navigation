import React, { useState } from 'react';
import { View, ScrollView } from 'react-native';
import Navigation, { withNavigationItem, NavigationProps } from 'hybrid-navigation';
import styles from './Styles';
import TopBar from './TopBar';
import { DemoActionRow, DemoHeroCard, DemoSection, DemoSegmentedControl } from './DemoUI';

export default withNavigationItem({
	backInteractive: false,
})(Noninteractive);

const icons = {
	back: require('./images/action_back.png'),
};

type GestureState = 'locked' | 'enabled';

function Noninteractive({ navigator, sceneId }: NavigationProps) {
	const [backInteractive, setBackInteractive] = useState(false);

	function handleBackClick() {
		navigator.pop();
	}

	function handleGestureChange(mode: GestureState) {
		const enabled = mode === 'enabled';
		Navigation.updateOptions(sceneId, {
			backInteractive: enabled,
		});
		setBackInteractive(enabled);
	}

	return (
		<View style={styles.screen}>
			<TopBar
				title="Back Interactive"
				navigator={navigator}
				showBackWhenPossible={backInteractive}
			/>
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow="Back gesture control"
						title={backInteractive ? 'Gesture Enabled' : 'Gesture Locked'}
						subtitle={
							backInteractive
								? 'Edge swipe back and top bar back button are active.'
								: 'Edge swipe and hardware back are blocked; use the explicit action below.'
						}
						statusLabel={backInteractive ? 'Unlocked' : 'Locked'}
						statusActive={backInteractive}
					>
						<DemoSegmentedControl<GestureState>
							value={backInteractive ? 'enabled' : 'locked'}
							onChange={handleGestureChange}
							options={[
								{ value: 'locked', label: 'Locked' },
								{ value: 'enabled', label: 'Enabled' },
							]}
						/>
					</DemoHeroCard>

					{backInteractive ? null : (
						<DemoSection title="Manual navigation">
							<DemoActionRow
								icon={icons.back}
								title="Back"
								description="Pop this scene using the explicit action."
								onPress={handleBackClick}
							/>
						</DemoSection>
					)}
				</View>
			</ScrollView>
		</View>
	);
}
