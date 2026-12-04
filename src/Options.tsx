import React, { useState, useEffect } from 'react';
import { View, Image, ScrollView, PixelRatio } from 'react-native';
import Navigation, {
	withNavigationItem,
	NavigationProps,
	ImageSource,
	TabBarStyle,
	TabItemInfo,
	useVisibleEffect,
} from 'hybrid-navigation';

import styles from './Styles';
import TopBar from './TopBar';
import demoTheme from './Theme';
import { DemoActionRow, DemoActionTile, DemoSection, DemoTileRow } from './DemoUI';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

export default withNavigationItem({
	tabItem: {
		key: 'options',
		title: 'Options',
		icon: Image.resolveAssetSource(require('./images/settings.png')),
	},
})(Options);

const icons = {
	screen: require('./images/action_screen.png'),
	status: require('./images/action_status.png'),
	lock: require('./images/action_lock.png'),
	rotate: require('./images/action_rotate.png'),
	tab: require('./images/action_tab.png'),
	badge: require('./images/action_badge.png'),
	image: require('./images/action_image.png'),
	palette: require('./images/action_palette.png'),
};

function Options({ sceneId, navigator }: NavigationProps<'Options'>) {
	const insets = useSafeAreaInsets();
	const [menuInteractive, setMenuInteractive] = useState(true);

	useVisibleEffect(() => {
		console.info('Page Options is visible');
		return () => {
			console.info('Page Options is invisible');
		};
	});

	useEffect(() => {
		console.info('Page Options mounted');
		return () => {
			console.info('Page Options unmounted');
		};
	}, []);

	function passOptions() {
		navigator.push('PassOptions');
	}

	function switchTab() {
		navigator.switchTab('navigation');
	}

	const [badges, setBadges] = useState<Array<TabItemInfo>>();

	function toggleTabBadge() {
		if (badges && badges[0].badge?.dot) {
			setBadges([
				{ key: 'navigation', badge: { hidden: true } },
				{ key: 'options', badge: { hidden: true } },
			]);
		} else {
			setBadges([
				{ key: 'navigation', badge: { hidden: false, dot: true } },
				{ key: 'options', badge: { hidden: false, text: '99' } },
			]);
		}
	}

	useEffect(() => {
		if (badges) {
			Navigation.setTabItem(sceneId, badges);
		}
	}, [badges, sceneId]);

	function statusBarStyle() {
		navigator.push('TopBarStyle');
	}

	function statusBarHidden() {
		navigator.push('StatusBarHidden');
	}

	function backInteractive() {
		navigator.push('Noninteractive');
	}

	function landscape() {
		navigator.push('Landscape');
	}

	async function toggleMenuInteractive() {
		const next = !menuInteractive;
		const res = await navigator.setMenuInteractive(next);
		if (res.ok) {
			setMenuInteractive(next);
		}
	}

	const [icon, setIcon] = useState<ImageSource>();

	function replaceTabIcon() {
		if (icon && icon.uri === 'flower') {
			setIcon(Image.resolveAssetSource(require('./images/settings.png')));
		} else {
			setIcon({ uri: 'flower', scale: PixelRatio.get() });
		}
	}

	useEffect(() => {
		if (icon) {
			Navigation.setTabItem(sceneId, {
				key: 'options',
				icon: {
					selected: icon,
				},
			});
		}
	}, [icon, sceneId]);

	const [tabItemColor, setTabItemColor] = useState<TabBarStyle>();

	function replaceTabItemColor() {
		if (tabItemColor && tabItemColor.tabBarItemSelectedColor === demoTheme.colors.accent) {
			setTabItemColor({
				tabBarItemSelectedColor: demoTheme.colors.tabSelected,
				tabBarItemNormalColor: demoTheme.colors.tabUnselected,
			});
		} else {
			setTabItemColor({
				tabBarItemSelectedColor: demoTheme.colors.accent,
				tabBarItemNormalColor: demoTheme.colors.tabUnselected,
			});
		}
	}

	useEffect(() => {
		if (tabItemColor) {
			Navigation.updateTabBar(sceneId, tabItemColor);
		}
	}, [tabItemColor, sceneId]);

	const [tabBarColor, setTabBarColor] = useState<TabBarStyle>();

	function updateTabBarColor() {
		if (tabBarColor && tabBarColor.tabBarBackgroundColor === demoTheme.colors.surfaceTint) {
			setTabBarColor({
				tabBarBackgroundColor: demoTheme.colors.surface,
				tabBarShadowImage: {
					color: demoTheme.colors.border,
				},
			});
		} else {
			setTabBarColor({
				tabBarBackgroundColor: demoTheme.colors.surfaceTint,
				tabBarShadowImage: {
					color: demoTheme.colors.border,
				},
			});
		}
	}

	useEffect(() => {
		if (tabBarColor) {
			Navigation.updateTabBar(sceneId, tabBarColor);
		}
	}, [tabBarColor, sceneId]);

	const badgeShown = Boolean(badges && badges[0].badge?.dot);
	const usingFlowerIcon = icon?.uri === 'flower';
	const activeItemColor = tabItemColor?.tabBarItemSelectedColor ?? demoTheme.colors.tabSelected;
	const activeBarColor = tabBarColor?.tabBarBackgroundColor ?? demoTheme.colors.surface;

	return (
		<View style={styles.screen}>
			<TopBar
				title="Options"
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
				contentContainerStyle={[
					styles.scrollContent,
					{ paddingBottom: insets.bottom + 24 },
				]}
			>
				<View style={styles.container}>
					<DemoSection title="Appearance & Screens" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.status}
								title="Status bar style"
								description="Light and dark themes"
								onPress={statusBarStyle}
							/>
							<DemoActionTile
								icon={icons.status}
								title="Status bar hidden"
								description="Show or hide status bar"
								onPress={statusBarHidden}
							/>
						</DemoTileRow>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.rotate}
								title="Landscape"
								description="Portrait, landscape, auto"
								onPress={landscape}
							/>
							<DemoActionTile
								icon={icons.screen}
								title="Custom top bar"
								description="Shared RN header"
								onPress={passOptions}
							/>
						</DemoTileRow>
					</DemoSection>

					<DemoSection title="Interaction">
						<DemoActionRow
							icon={icons.lock}
							title="Leave guard"
							description="Ask for confirmation before leaving a scene."
							onPress={() => navigator.push('LeaveGuard')}
						/>
						<DemoActionRow
							icon={icons.lock}
							title={
								menuInteractive ? 'Disable drawer gesture' : 'Enable drawer gesture'
							}
							description="Allow or block edge swipe to open the drawer."
							badge={menuInteractive ? 'On' : 'Off'}
							badgeActive={menuInteractive}
							onPress={toggleMenuInteractive}
						/>
						<DemoActionRow
							icon={icons.lock}
							title="Back gesture"
							description="Lock or unlock swipe back and system back."
							onPress={backInteractive}
						/>
					</DemoSection>

					<DemoSection title="Tab bar" plain>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.badge}
								title={badgeShown ? 'Hide tab badge' : 'Show tab badge'}
								description="Dot and count badges"
								badge={badgeShown ? 'On' : 'Off'}
								active={badgeShown}
								onPress={toggleTabBadge}
							/>
							<DemoActionTile
								icon={icons.image}
								title="Switch tab icon"
								description="Default ↔ Flower"
								badge={usingFlowerIcon ? 'Flower' : 'Default'}
								active={usingFlowerIcon}
								onPress={replaceTabIcon}
							/>
						</DemoTileRow>
						<DemoTileRow>
							<DemoActionTile
								icon={icons.palette}
								title="Tab item color"
								description="Cobalt ↔ Teal"
								swatchColor={activeItemColor}
								active={activeItemColor === demoTheme.colors.accent}
								onPress={replaceTabItemColor}
							/>
							<DemoActionTile
								icon={icons.palette}
								title="Tab bar color"
								description="White ↔ Soft tint"
								swatchColor={activeBarColor}
								active={activeBarColor === demoTheme.colors.surfaceTint}
								onPress={updateTabBarColor}
							/>
						</DemoTileRow>
					</DemoSection>

					<DemoSection title="Navigation">
						<DemoActionRow
							icon={icons.tab}
							title="Switch to Navigation"
							description="Jump back to the Navigation tab."
							onPress={switchTab}
						/>
					</DemoSection>
				</View>
			</ScrollView>
		</View>
	);
}
