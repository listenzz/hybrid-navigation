import React, { useRef, useState } from 'react';
import { ScrollView, View } from 'react-native';
import Navigation, {
	BeforeRemoveSource,
	LeaveAction,
	Navigator,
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
	const promptingRef = useRef(false);

	const guarded = guardMode === 'guarded';

	useBeforeRemove(guarded, async event => {
		if (promptingRef.current) {
			return;
		}
		promptingRef.current = true;
		setBlockedCount(count => count + 1);
		setLastAction(event.action);
		setLastSource(event.source);
		try {
			const host = (await Navigator.current()) ?? navigator;
			const result = await host.showModal('ConfirmModal', {
				title: 'Leave this scene?',
				message: 'This leave action was intercepted by the leave guard. Leave anyway?',
				action: event.action,
				source: event.source,
				cancelText: 'Stay',
				confirmText: 'Leave anyway',
				destructive: true,
			});
			if (result.status === 'ok' && result.data?.confirmed) {
				await event.proceed();
			}
		} finally {
			promptingRef.current = false;
		}
	});

	function closeSelf() {
		navigator.closeSelf();
	}

	function closeSelfBypass() {
		navigator.closeSelf({ bypassBeforeRemove: true });
	}

	function closeExternally() {
		Navigation.dispatch(sceneId, 'close');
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
						eyebrow="Leave guard"
						title={guarded ? 'Guard Active' : 'Guard Disabled'}
						subtitle={
							guarded
								? 'Swipe back, press back, or tap an action below to prompt for confirmation.'
								: 'Back gestures and leave actions proceed immediately.'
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

					<DemoSection title="Leave actions" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.back}
								title="Close self"
								description="Close current scene"
								onPress={closeSelf}
							/>
							<DemoActionTile
								icon={icons.unlock}
								title="Force close"
								description="Bypass leave guard"
								onPress={closeSelfBypass}
							/>
						</DemoTileRow>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.home}
								title="Pop to root"
								description="Collapse stack"
								onPress={popToRoot}
							/>
							<DemoActionTile
								icon={icons.pop}
								title="Close externally"
								description="Trigger external close"
								onPress={closeExternally}
							/>
						</DemoTileRow>
					</DemoSection>

					<DemoSection title="Stack">
						<DemoActionRow
							icon={icons.push}
							title="Push another guarded scene"
							description="Stack multiple guarded scenes to test multi-scene pop to root."
							onPress={pushAnother}
						/>
					</DemoSection>
				</View>
			</ScrollView>
		</View>
	);
}
