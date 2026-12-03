import React, { useState, useEffect } from 'react';
import { Text, View, ScrollView, Image, TextInput } from 'react-native';
import { KeyboardInsetsView } from '@sdcx/keyboard-insets';

import styles from './Styles';
import { DemoActionRow, DemoActionTile, DemoHeroCard, DemoSection, DemoTileRow } from './DemoUI';
import Navigation, {
	RESULT_OK,
	withNavigationItem,
	NavigationProps,
	NavigationResult,
	useSceneState,
	useVisibleEffect,
} from 'hybrid-navigation';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import TopBar from './TopBar';
import demoTheme from './Theme';

export default withNavigationItem({
	tabItem: {
		key: 'navigation',
		title: 'Navigation',
		icon: Image.resolveAssetSource(require('./images/navigation.png')),
	},
})(NavigationScreen);

const icons = {
	push: require('./images/action_push.png'),
	pop: require('./images/action_pop.png'),
	home: require('./images/action_home.png'),
	redirect: require('./images/action_redirect.png'),
	present: require('./images/action_present.png'),
	modal: require('./images/action_modal.png'),
	result: require('./images/action_result.png'),
	tab: require('./images/action_tab.png'),
	graph: require('./images/action_graph.png'),
};

function NavigationScreen({ navigator, sceneId, popToId }: NavigationProps<'Navigation'>) {
	const insets = useSafeAreaInsets();
	const sceneState = useSceneState();
	const [text, setText] = useState<string>();
	const [error, setError] = useState<string>();
	const [isRoot, setIsRoot] = useState(false);

	useEffect(() => {
		navigator.isStackRoot().then(root => {
			setIsRoot(root);
		});
	}, [navigator]);

	useVisibleEffect(() => {
		let mounted = true;
		navigator.isStackRoot().then(root => {
			if (mounted) {
				setIsRoot(root);
			}
		});
		return () => {
			mounted = false;
		};
	});

	useVisibleEffect(() => {
		console.info(`Page Navigation is visible [${sceneId}]`);
		return () => console.info(`Page Navigation is invisible [${sceneId}]`);
	});

	useEffect(() => {
		console.info(`Page Navigation mounted [${sceneId}]`);
		return () => {
			console.info(`Page Navigation unmounted [${sceneId}]`);
		};
	}, [sceneId]);

	useEffect(() => {
		navigator.setResult(RESULT_OK, { backId: sceneId });
	}, [navigator, sceneId]);

	async function push() {
		const props: { popToId?: string } = {};
		if (!isRoot) {
			if (popToId !== undefined) {
				props.popToId = popToId;
			} else {
				props.popToId = sceneId;
			}
		}
		await navigator.push('Navigation', props);
	}

	async function pop() {
		await navigator.pop();
	}

	async function popTo() {
		if (popToId) {
			await navigator.popTo(popToId);
		}
	}

	async function popToRoot() {
		await navigator.popToRoot();
	}

	async function redirectTo() {
		if (isRoot) {
			return;
		}
		if (popToId !== undefined) {
			await navigator.redirectTo('Navigation', {
				popToId,
			});
		} else {
			await navigator.redirectTo('Navigation');
		}
	}

	async function printRouteGraph() {
		const graph = await Navigation.routeGraph();
		console.log(JSON.stringify(graph, null, 2));
		const route = await Navigation.currentRoute();
		console.log(JSON.stringify(route, null, 2));
	}

	async function switchTab() {
		await navigator.switchTab('options');
	}

	function handleResult(result: NavigationResult<{ text?: string }>) {
		if (result.status === 'ok') {
			setText(result.data?.text);
			setError(undefined);
		} else if (result.status === 'blocked') {
			setText(undefined);
			setError(`Action blocked (${result.reason}).`);
		} else {
			setText(undefined);
			setError(`Action canceled (${result.reason}).`);
		}
	}

	async function present() {
		const result = await navigator.present('Result');
		handleResult(result);
	}

	function showModal() {
		(async function show() {
			const result = await navigator.showModal('ReactModal');
			handleResult(result);
		})();
	}

	async function testAwaitResult() {
		while (true) {
			const result = await navigator.present('Result');
			if (result.status === 'blocked' && result.reason === 'already_presenting') {
				const route = await Navigation.currentRoute();
				if (route?.mode === 'modal' && route.presentingId) {
					await Navigation.result(route.presentingId, route.requestCode);
					continue;
				}
			}
			handleResult(result);
			break;
		}
	}

	function renderResult() {
		if (text === undefined) {
			return null;
		}
		return <Text style={styles.result}>received text：{text}</Text>;
	}

	function renderError() {
		if (error === undefined) {
			return null;
		}
		return <Text style={[styles.result, styles.resultError]}>{error}</Text>;
	}

	const [input, setInput] = useState<string>();
	const [inputFocused, setInputFocused] = useState(false);
	const bottomInputSpace = insets.bottom + 82;
	const shortSceneId = sceneId.length > 10 ? `${sceneId.slice(0, 8)}…` : sceneId;

	function handleTextChanged(txt: string) {
		setInput(txt);
	}

	return (
		<View style={styles.screen}>
			<TopBar
				title="RN navigation"
				navigator={navigator}
				leftAction={{
					label: 'Menu',
					accessibilityLabel: 'Menu',
					icon: require('./images/menu.png'),
					onPress: () => {
						navigator.toggleMenu();
					},
				}}
			/>
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
				contentContainerStyle={[styles.scrollContent, { paddingBottom: bottomInputSpace }]}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow={isRoot ? 'Root scene' : 'Stack scene'}
						title={isRoot ? 'Hybrid Navigation' : 'Pushed Navigation'}
						subtitle={
							isRoot
								? 'Native stack, drawer, tabs, and modal transitions.'
								: 'Use stack actions below to pop, redirect, or return to root.'
						}
						statusLabel={sceneState}
						statusActive={sceneState === 'visible'}
						chips={[
							{ label: 'ID', value: shortSceneId },
							...(popToId ? [{ label: 'Target', value: 'First pushed' }] : []),
						]}
					/>

					{renderResult()}
					{renderError()}

					<DemoSection title="Stack" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.push}
								title="Push scene"
								description="Push a new Navigation scene onto the current stack."
								emphasis="primary"
								onPress={push}
							/>
						</DemoTileRow>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.pop}
								title="Pop scene"
								description="Back one scene"
								onPress={pop}
								disabled={isRoot}
							/>
							<DemoActionTile
								icon={icons.pop}
								title="Pop to first"
								description="Back to first pushed"
								onPress={popTo}
								disabled={popToId === undefined}
							/>
						</DemoTileRow>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.home}
								title="Pop to root"
								description="Collapse stack"
								onPress={popToRoot}
								disabled={isRoot}
							/>
							<DemoActionTile
								icon={icons.redirect}
								title="Redirect"
								description="Replace current"
								onPress={redirectTo}
								disabled={isRoot}
							/>
						</DemoTileRow>
					</DemoSection>

					<DemoSection title="Presentation" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.present}
								title="Present result"
								description="Open & await text"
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

					<DemoSection title="Flow & Debug">
						<DemoActionRow
							icon={icons.result}
							title="Await modal result"
							description="Exercise the blocked-result handoff flow."
							onPress={testAwaitResult}
						/>
						<DemoActionRow
							icon={icons.tab}
							title="Switch to Options"
							description="Jump to the Options tab from the root scene."
							onPress={switchTab}
							disabled={!isRoot}
						/>
						<DemoActionRow
							icon={icons.graph}
							title="Print route graph"
							description="Log the current route graph and active route."
							onPress={printRouteGraph}
						/>
					</DemoSection>
				</View>
			</ScrollView>
			<KeyboardInsetsView
				extraHeight={16}
				style={[styles.keyboard, inputFocused && styles.keyboardFocused]}
			>
				<View
					style={[
						styles.bottomInputFrame,
						inputFocused && styles.bottomInputFrameFocused,
						{ marginBottom: insets.bottom + 14 },
					]}
				>
					<View
						style={[
							styles.bottomInputMarker,
							inputFocused && styles.bottomInputMarkerFocused,
						]}
					/>
					<TextInput
						style={styles.input2}
						onChangeText={handleTextChanged}
						onFocus={() => {
							setInputFocused(true);
						}}
						onBlur={() => setInputFocused(false)}
						autoFocus={false}
						value={input}
						placeholder={'Keyboard input'}
						placeholderTextColor={demoTheme.colors.textSubtle}
						selectionColor={demoTheme.colors.primary}
						underlineColorAndroid="transparent"
					/>
				</View>
			</KeyboardInsetsView>
		</View>
	);
}
