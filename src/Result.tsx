import React, { useState, useEffect } from 'react';
import { TextInput, ScrollView, View, TouchableOpacity, Text, StyleSheet } from 'react-native';
import styles from './Styles';
import { DemoActionRow, DemoActionTile, DemoSection, DemoTileRow } from './DemoUI';

import Navigation, {
	RESULT_OK,
	withNavigationItem,
	NavigationProps,
	useVisibleEffect,
	BarStyleDarkContent,
} from 'hybrid-navigation';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import TopBar from './TopBar';
import demoTheme from './Theme';

export default withNavigationItem({
	statusBarStyle: BarStyleDarkContent,
})(Result);

const icons = {
	push: require('./images/action_push.png'),
	home: require('./images/action_home.png'),
	present: require('./images/action_present.png'),
	modal: require('./images/action_modal.png'),
	graph: require('./images/action_graph.png'),
};

function Result({ navigator, sceneId }: NavigationProps) {
	const [text, setText] = useState('');
	const [isRoot, setIsRoot] = useState(false);
	const [inputFocused, setInputFocused] = useState(false);
	const insets = useSafeAreaInsets();
	const bottomPadding = insets.bottom > 0 ? insets.bottom : 16;

	useEffect(() => {
		navigator.isStackRoot().then(root => {
			setIsRoot(root);
		});
	}, [navigator]);

	useVisibleEffect(() => {
		console.info(`Page Result is visible [${sceneId}]`);
		return () => console.info(`Page Result is invisible [${sceneId}]`);
	});

	function popToRoot() {
		navigator.popToRoot();
	}

	function pushToReact() {
		navigator.push('Result');
	}

	async function sendResult() {
		navigator.setResult(RESULT_OK, {
			text: text || '',
		});
		await navigator.dismiss();
	}

	function handleTextChanged(value: string) {
		setText(value);
	}

	async function present() {
		await navigator.present('Result');
	}

	async function showModal() {
		await navigator.showModal('ReactModal');
	}

	async function printRouteGraph() {
		const graph = await Navigation.routeGraph();
		console.log(JSON.stringify(graph, null, 2));
		const route = await Navigation.currentRoute();
		console.log(JSON.stringify(route, null, 2));
	}

	return (
		<View style={styles.screen}>
			<TopBar
				title="RN result"
				navigator={navigator}
				rightAction={
					isRoot
						? {
								label: 'Cancel',
								accessibilityLabel: 'Cancel',
								icon: require('./images/cancel.png'),
								onPress: () => {
									navigator.dismiss();
								},
						  }
						: undefined
				}
			/>
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
				contentContainerStyle={[
					styles.container,
					{ paddingBottom: bottomPadding },
				]}
			>
				<DemoSection title="Return value">
					<View style={styles.inputPanel}>
						<View style={[styles.inputFrame, inputFocused && styles.inputFrameFocused]}>
							<TextInput
								style={styles.input}
								onChangeText={handleTextChanged}
								onFocus={() => setInputFocused(true)}
								onBlur={() => setInputFocused(false)}
								value={text}
								placeholder={'Enter text to return'}
								placeholderTextColor={demoTheme.colors.textSubtle}
								selectionColor={demoTheme.colors.primary}
								textAlignVertical="center"
								underlineColorAndroid="transparent"
							/>
						</View>
						<TouchableOpacity
							activeOpacity={0.82}
							style={localStyles.sendButton}
							onPress={sendResult}
							accessibilityRole="button"
							accessibilityLabel="Send data back"
						>
							<Text style={localStyles.sendButtonText}>Send data back</Text>
						</TouchableOpacity>
					</View>
				</DemoSection>

				<DemoSection title="Scene actions" plain>
					<DemoTileRow>
						<DemoActionTile
							icon={icons.push}
							title="Push result"
							description="Push on this stack"
							onPress={pushToReact}
						/>
						<DemoActionTile
							icon={icons.home}
							title="Pop to home"
							description="Return to root"
							onPress={popToRoot}
							disabled={isRoot}
						/>
					</DemoTileRow>
					<DemoTileRow>
						<DemoActionTile
							icon={icons.present}
							title="Present"
							description="Nested Result scene"
							onPress={present}
						/>
						<DemoActionTile
							icon={icons.modal}
							title="Show modal"
							description="Bottom action sheet"
							onPress={showModal}
						/>
					</DemoTileRow>
				</DemoSection>

				<DemoSection title="Debug">
					<DemoActionRow
						icon={icons.graph}
						title="Print route graph"
						description="Log the current route graph and active route."
						onPress={printRouteGraph}
					/>
				</DemoSection>
			</ScrollView>
		</View>
	);
}

const localStyles = StyleSheet.create({
	sendButton: {
		height: 46,
		borderRadius: demoTheme.radius.md,
		backgroundColor: demoTheme.colors.primary,
		alignItems: 'center',
		justifyContent: 'center',
		marginTop: 10,
	},
	sendButtonText: {
		color: demoTheme.colors.surface,
		fontSize: 15,
		fontWeight: '600',
	},
});
