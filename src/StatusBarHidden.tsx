import React, { useState } from 'react';
import { ScrollView } from 'react-native';
import Navigation, { withNavigationItem, NavigationProps } from 'hybrid-navigation';
import { SafeAreaView } from 'react-native-safe-area-context';
import styles from './Styles';
import { DemoActionRow, DemoHeroCard, DemoSection, DemoSegmentedControl } from './DemoUI';

export default withNavigationItem({
	statusBarHidden: true,
})(StatusBarHidden);

const icons = {
	push: require('./images/action_push.png'),
	back: require('./images/action_back.png'),
};

type VisibilityMode = 'hidden' | 'visible';

function StatusBarHidden({ navigator, sceneId }: NavigationProps) {
	const [mode, setMode] = useState<VisibilityMode>('hidden');

	function statusBarHiddenPage() {
		navigator.push('StatusBarHidden');
	}

	function handleVisibilityChange(next: VisibilityMode) {
		setMode(next);
		Navigation.updateOptions(sceneId, { statusBarHidden: next === 'hidden' });
	}

	function goBack() {
		navigator.pop();
	}

	return (
		<SafeAreaView style={styles.screen} edges={['top', 'bottom']}>
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
				contentContainerStyle={styles.container}
			>
				<DemoHeroCard
					eyebrow="System chrome"
					title={mode === 'hidden' ? 'Status Bar Hidden' : 'Status Bar Visible'}
					subtitle="Toggle system status bar visibility dynamically without disturbing scene insets."
					statusLabel={mode === 'hidden' ? 'Hidden' : 'Visible'}
					statusActive={mode === 'visible'}
				>
					<DemoSegmentedControl<VisibilityMode>
						value={mode}
						onChange={handleVisibilityChange}
						options={[
							{ value: 'hidden', label: 'Hidden' },
							{ value: 'visible', label: 'Visible' },
						]}
					/>
				</DemoHeroCard>

				<DemoSection title="Actions">
					<DemoActionRow
						icon={icons.push}
						title="Push hidden scene"
						description="Open another StatusBarHidden scene on this stack."
						onPress={statusBarHiddenPage}
					/>
					<DemoActionRow
						icon={icons.back}
						title="Back"
						description="Return to the previous scene."
						onPress={goBack}
					/>
				</DemoSection>
			</ScrollView>
		</SafeAreaView>
	);
}
