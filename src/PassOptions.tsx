import React from 'react';
import { View, ScrollView } from 'react-native';
import { NavigationProps } from 'hybrid-navigation';

import styles from './Styles';
import TopBar from './TopBar';
import { DemoHeroCard } from './DemoUI';

export default function PassOptions({ navigator }: NavigationProps) {
	return (
		<View style={styles.screen}>
			<TopBar title="Pass Options" navigator={navigator} />
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow="Navigation options"
						title="Shared RN TopBar"
						subtitle="This scene receives navigation options and renders seamlessly with the shared React Native top bar."
						statusLabel="Configured"
						chips={[
							{ label: 'Bar', value: 'Custom RN' },
							{ label: 'Safe area', value: 'Synced' },
						]}
					/>
				</View>
			</ScrollView>
		</View>
	);
}
