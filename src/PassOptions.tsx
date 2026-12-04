import React from 'react';
import { View, ScrollView } from 'react-native';
import { NavigationProps } from 'hybrid-navigation';

import styles from './Styles';
import TopBar from './TopBar';
import { DemoHeroCard } from './DemoUI';

export default function PassOptions({ navigator }: NavigationProps) {
	return (
		<View style={styles.screen}>
			<TopBar title="Custom Top Bar" navigator={navigator} />
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow="Top bar"
						title="Shared RN Top Bar"
						subtitle="A lightweight scene rendered with the shared React Native header and synced safe-area insets."
						statusLabel="Active"
						chips={[
							{ label: 'Header', value: 'Custom RN' },
							{ label: 'Safe area', value: 'Synced' },
						]}
					/>
				</View>
			</ScrollView>
		</View>
	);
}
