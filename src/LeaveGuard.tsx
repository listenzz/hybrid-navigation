import React, { useState } from 'react';
import { Alert, ScrollView, View } from 'react-native';
import Navigation, {
	BeforeRemoveSource,
	LeaveAction,
	NavigationProps,
	useBeforeRemove,
	useSceneState,
} from 'hybrid-navigation';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import styles from './Styles';
import TopBar from './TopBar';
import {
	DemoActionRow,
	DemoActionTile,
	DemoHeroCard,
	DemoSection,
	DemoSegmentedControl,
	DemoTileRow,
} from './DemoUI';

const icons = {
	back: require('./images/action_back.png'),
	pop: require('./images/action_pop.png'),
	unlock: require('./images/action_unlock.png'),
	push: require('./images/action_push.png'),
	home: require('./images/action_home.png'),
};

type GuardMode = 'guarded' | 'unlocked';

export default function LeaveGuard({ navigator, sceneId }: NavigationProps<'LeaveGuard'>) {
	const insets = useSafeAreaInsets();
	const visible = useSceneState() === 'visible';
	const [guardMode, setGuardMode] = useState<GuardMode>('guarded');
	const [blockedCount, setBlockedCount] = useState(0);
	const [lastAction, setLastAction] = useState<LeaveAction>();
	const [lastSource, setLastSource] = useState<BeforeRemoveSource>();

	const guarded = guardMode === 'guarded';

	useBeforeRemove(guarded, async event => {
		setBlockedCount(count => count + 1);
		setLastAction(event.action);
		setLastSource(event.source);
		const leave = await new Promise<boolean>(resolve => {
			Alert.alert(
				'Leave this scene?',
				`Intercepted "${event.action}" (source: "${event.source}") via useBeforeRemove. Choose Leave anyway to proceed.`,
				[
					{ text: 'Stay', style: 'cancel', onPress: () => resolve(false) },
					{ text: 'Leave anyway', style: 'destructive', onPress: () => resolve(true) },
				],
				{ onDismiss: () => resolve(false) },
			);
		});
		if (leave) {
			await event.proceed();
		}
	});

	function closeSelf() {
		navigator.closeSelf();
	}

	function closeSelfBypass() {
		navigator.closeSelf({ bypassBeforeRemove: true });
	}

	function closeExternally() {
		Navigation.dispatch(sceneId, 'close', { target: 'self' });
	}

	function pushAnother() {
		navigator.push('LeaveGuard');
	}

	function popToRoot() {
		navigator.popToRoot();
	}

	return (
		<View style={styles.screen}>
			<TopBar title="Leave Guard" navigator={navigator} />
			<ScrollView
				contentInsetAdjustmentBehavior="never"
				automaticallyAdjustContentInsets={false}
				contentInset={{ top: 0, left: 0, bottom: 0, right: 0 }}
				contentContainerStyle={[
					styles.scrollContent,
					{ paddingBottom: insets.bottom + 24 },
				]}
			>
				<View style={styles.container}>
					<DemoHeroCard
						eyebrow="useBeforeRemove"
						title={guarded ? 'Guard Active' : 'Guard Disabled'}
						subtitle={
							guarded
								? 'Swipe back, press hardware back, or tap any leave action below to trigger confirmation.'
								: 'Back gestures and navigation actions proceed immediately.'
						}
						statusLabel={visible ? 'visible' : 'hidden'}
						statusActive={visible}
						chips={[
							{ label: 'Prompts', value: String(blockedCount) },
							...(lastAction ? [{ label: 'Last action', value: lastAction }] : []),
							...(lastSource ? [{ label: 'Last source', value: lastSource }] : []),
						]}
					>
						<DemoSegmentedControl<GuardMode>
							value={guardMode}
							onChange={setGuardMode}
							options={[
								{ value: 'guarded', label: 'Guarded' },
								{ value: 'unlocked', label: 'Unlocked' },
							]}
						/>
					</DemoHeroCard>

					<DemoSection title="Leave triggers" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.back}
								title="Close self"
								description="source: self"
								onPress={closeSelf}
							/>
							<DemoActionTile
								icon={icons.unlock}
								title="Close (bypass)"
								description="Skip guard via bypassBeforeRemove"
								onPress={closeSelfBypass}
							/>
						</DemoTileRow>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.home}
								title="Pop to root"
								description="Stack popToRoot"
								onPress={popToRoot}
							/>
							<DemoActionTile
								icon={icons.pop}
								title="Close externally"
								description="Navigation.dispatch · source: external"
								onPress={closeExternally}
							/>
						</DemoTileRow>
					</DemoSection>

					<DemoSection title="Stack">
						<DemoActionRow
							icon={icons.push}
							title="Push another guarded scene"
							description="Stack multiple guarded scenes to test multi-page popToRoot."
							onPress={pushAnother}
						/>
					</DemoSection>
				</View>
			</ScrollView>
		</View>
	);
}
