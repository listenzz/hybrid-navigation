export type Color = string;
export type ImageSource = {
	uri: string;
	scale?: number;
	height?: number;
	width?: number;
};
export const BarStyleLightContent = 'light-content';
export type BarStyleLightContent = typeof BarStyleLightContent;
export const BarStyleDarkContent = 'dark-content';
export type BarStyleDarkContent = typeof BarStyleDarkContent;
export type BarStyle = BarStyleLightContent | BarStyleDarkContent;
export type ScreenOrientation = 'portrait' | 'landscape' | 'auto';

export interface NavigationOption {
	screenBackgroundColor?: Color; // 页面背景，默认是白色
	statusBarHidden?: boolean; // 是否隐藏状态栏
	statusBarStyle?: BarStyle; // 状态栏样式，可选项有 `BarStyleLightContent` 和 `BarStyleDarkContent`
	navigationBarColorAndroid?: Color; // Android 底部虚拟按钮背景颜色
	navigationBarHiddenAndroid?: boolean; // 是否隐藏 Android 底部的虚拟导航栏
	displayCutoutWhenLandscapeAndroid?: boolean; // 横屏时，是否将界面延伸至刘海区域，默认 true
	homeIndicatorAutoHiddenIOS?: boolean; // 是否隐藏 Home 指示器，默认 false

	backInteractive?: boolean; // 是否允许侧滑返回或通过返回键返回
	orientation?: ScreenOrientation; // 页面方向策略：portrait | landscape | auto
}

export interface NavigationItem extends NavigationOption {
	animatedTransition?: boolean;
	prewarmPush?: boolean; // 是否对当前页面的有动画同向全屏主栈 push 启用离屏首帧预热，未设置时继承 DefaultOptions.prewarmPush
	tabItem?: TabItem;
}

export interface TabItem {
	key?: string;
	title: string;
	icon?: ImageSource;
	unselectedIcon?: ImageSource;
}

export interface ShadowImage {
	image?: ImageSource;
	color?: Color;
}

export interface DefaultOptions {
	screenBackgroundColor?: Color; // 页面背景，默认是白色
	injectInitialMetrics?: boolean; // 同向全屏场景的首帧安全区，默认关闭
	prewarmPush?: boolean; // 是否对有动画的同向全屏主栈 push 启用离屏 Fabric 首帧预热（默认 false）
	statusBarStyle?: BarStyle; // 状态栏样式，可选项有 `BarStyleLightContent` 和 `BarStyleDarkContent`
	navigationBarColorAndroid?: Color; // 底部虚拟键背景颜色，仅对 Android 8.0 以上版本生效
	displayCutoutWhenLandscapeAndroid?: boolean; // 横屏时，是否将界面延伸至刘海区域，默认 true
	orientation?: ScreenOrientation; // 默认全局方向策略，默认为 portrait

	tabBarBackgroundColor?: Color; // 底部 TabBar 背景颜色，请勿使用带透明度的颜色。
	tabBarShadowImage?: ShadowImage; // 底部 TabBar 阴影图片。对于 iOS, 只有同时设置了 tabBarBackgroundColor 才会生效
	tabBarItemSelectedColor?: Color; // 底部 TabBarItem icon 选中颜色
	tabBarItemNormalColor?: Color; // 底部 TabBarItem icon 未选中颜色，默认为 #666666
	tabBarBadgeColor?: Color; //  Tab badge 颜色
}

export type TabBarStyle = Pick<
	DefaultOptions,
	| 'tabBarBackgroundColor'
	| 'tabBarShadowImage'
	| 'tabBarItemSelectedColor'
	| 'tabBarItemNormalColor'
>;

interface TabItemInfoBase {
	title?: string;
	badge?: {
		text?: string;
		hidden: boolean;
		dot?: boolean;
	};
	icon?: {
		selected: ImageSource;
		unselected?: ImageSource;
	};
}

export type TabItemInfo =
	| (TabItemInfoBase & { index: number; key?: string })
	| (TabItemInfoBase & { key: string; index?: number });
