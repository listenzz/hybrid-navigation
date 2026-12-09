import React from 'react';
import { View, Text, StyleSheet, TouchableHighlight } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { showNavigationSnapshotOverlay } from './SnapshotOverlay';
import withBottomModal from './withBottomModal';
import { DemoSceneStateBadge } from './DemoUI';
import demoTheme from './Theme';
import {
	RESULT_OK,
	NavigationProps,
	useVisibleEffect,
} from 'hybrid-navigation';

function ReactModal({ navigator, sceneId }: NavigationProps<'ReactModal'>) {
	const insets = useSafeAreaInsets();

	useVisibleEffect(() => {
		console.info(`Page ReactModal is visible [${sceneId}]`);
		return () => console.info(`Page ReactModal is invisible [${sceneId}]`);
	});

	const actionSheets = [
		{
			text: 'Close with result',
			onPress: () => navigator.closeSelf({
				result: { code: RESULT_OK, data: { text: 'Modal result', backId: sceneId } },
			}),
		},
		{ text: 'Show nested modal', onPress: () => navigator.showModal('ReactModal') },
		{ text: 'Navigation snapshot', onPress: showNavigationSnapshotOverlay },
	];

	const renderItem = (text: string, onPress: () => void, muted = false) => {
		return (
			<TouchableHighlight onPress={onPress} underlayColor={demoTheme.colors.rowPressed}>
				<View style={styles.item}>
					<Text style={[styles.itemText, muted && styles.itemTextMuted]}>{text}</Text>
				</View>
			</TouchableHighlight>
		);
	};

	return (
		<View style={styles.container}>
			<View
				style={[
					styles.header,
					{
						paddingLeft: Math.max(14, insets.left),
						paddingRight: Math.max(14, insets.right),
					},
				]}
			>
				<View style={styles.handle} />
				<View style={styles.headerRow}>
					<Text style={styles.headerTitle}>Modal</Text>
					<DemoSceneStateBadge />
				</View>
			</View>
			{actionSheets.map(({ text, onPress }, index) => {
				const isLast = index === actionSheets.length - 1;
				return (
					<View key={text} style={!isLast && styles.divider}>
						{renderItem(text, onPress)}
					</View>
				);
			})}
			<View style={styles.itemCancel}>{renderItem('Cancel', () => navigator.closeSelf(), true)}</View>
		</View>
	);
}

export default withBottomModal({ safeAreaColor: demoTheme.colors.surface })(ReactModal);

const styles = StyleSheet.create({
	container: {
		backgroundColor: demoTheme.colors.background,
		borderTopLeftRadius: 16,
		borderTopRightRadius: 16,
		overflow: 'hidden',
	},
	header: {
		backgroundColor: demoTheme.colors.surface,
		alignItems: 'center',
		paddingTop: 8,
		paddingBottom: 8,
		paddingHorizontal: 14,
		borderBottomWidth: StyleSheet.hairlineWidth,
		borderBottomColor: demoTheme.colors.border,
	},
	handle: {
		width: 34,
		height: 3.5,
		borderRadius: 2,
		backgroundColor: demoTheme.colors.chevron,
		marginBottom: 8,
	},
	headerRow: {
		width: '100%',
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
	},
	headerTitle: {
		color: demoTheme.colors.textSubtle,
		fontSize: 11,
		fontWeight: '600',
		letterSpacing: 0.6,
		textTransform: 'uppercase',
	},
	item: {
		height: 46,
		justifyContent: 'center',
		alignItems: 'center',
		backgroundColor: demoTheme.colors.surface,
	},
	divider: {
		borderBottomWidth: StyleSheet.hairlineWidth,
		borderBottomColor: demoTheme.colors.border,
	},
	itemCancel: {
		marginTop: 6,
		backgroundColor: demoTheme.colors.surface,
	},
	itemText: {
		fontSize: 15,
		fontWeight: '600',
		color: demoTheme.colors.text,
	},
	itemTextMuted: {
		color: demoTheme.colors.textMuted,
		fontWeight: '500',
	},
});
