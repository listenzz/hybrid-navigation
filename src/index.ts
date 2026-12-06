import { Image } from 'react-native';
import Navigation, {
	DeepLink,
	Drawer,
	Screen,
	Tabs,
	Stack,
} from 'hybrid-navigation';
import NavigationScreen from './Navigation';
import Result from './Result';
import Options from './Options';
import Menu from './Menu';
import LeaveGuard from './LeaveGuard';
import PassOptions from './PassOptions';

import Noninteractive from './Noninteractive';
import TopBarStyle from './TopBarStyle';
import ReactModal from './ReactModal';
import ConfirmModal from './ConfirmModal';
import StatusBarHidden from './StatusBarHidden';
import Landscape from './Landscape';
import SafeAreaContextHOC from './SafeAreaContextHOC';
import demoTheme from './Theme';

// 设置全局样式
Navigation.setDefaultOptions({
	injectInitialMetrics: true,
	screenBackgroundColor: demoTheme.colors.background,
	statusBarStyle: 'dark-content',
	navigationBarColorAndroid: demoTheme.colors.surface,

	tabBarBackgroundColor: demoTheme.colors.surface,

	tabBarShadowImage: {
		color: demoTheme.colors.border,
	},
	tabBarItemNormalColor: demoTheme.colors.tabUnselected,
	tabBarItemSelectedColor: demoTheme.colors.tabSelected,
});

// 开始注册组件，即基本页面单元

Navigation.startRegisterComponent(SafeAreaContextHOC);

Navigation.registerComponent('Navigation', () => NavigationScreen, {
	options: {
		tabItem: {
			key: 'navigation',
			title: 'Navigation',
			icon: Image.resolveAssetSource(require('./images/navigation.png')),
		},
	},
});
Navigation.registerComponent('Result', () => Result, {
	path: '/result',
	mode: 'present',
	options: {
		statusBarStyle: 'dark-content',
	},
});
Navigation.registerComponent('Options', () => Options, {
	path: '/options',
	options: {
		tabItem: {
			key: 'options',
			title: 'Options',
			icon: Image.resolveAssetSource(require('./images/settings.png')),
		},
	},
});
Navigation.registerComponent('Menu', () => Menu, { path: '/menu' });
Navigation.registerComponent('LeaveGuard', () => LeaveGuard, { path: '/leaveGuard' });
Navigation.registerComponent('PassOptions', () => PassOptions);

Navigation.registerComponent('Noninteractive', () => Noninteractive, {
	options: {
		backInteractive: false,
	},
});
Navigation.registerComponent('StatusBarHidden', () => StatusBarHidden, {
	options: {
		statusBarHidden: true,
	},
});
Navigation.registerComponent('TopBarStyle', () => TopBarStyle, {
	path: '/topBarStyle/:who',
	dependency: 'Options',
	options: {
		statusBarStyle: 'light-content',
	},
});

Navigation.registerComponent('ReactModal', () => ReactModal, {
	path: '/modal',
	mode: 'modal',
	options: {
		navigationBarColorAndroid: demoTheme.colors.surface,
	},
});
Navigation.registerComponent('ConfirmModal', () => ConfirmModal);

Navigation.registerComponent('Landscape', () => Landscape, {
	options: {
		statusBarHidden: true,
		backInteractive: false,
		orientation: 'landscape',
		homeIndicatorAutoHiddenIOS: true,
	},
});

// 完成注册组件
Navigation.endRegisterComponent();

const tabs: Tabs = {
	tabs: {
		children: [{ screen: { moduleName: 'Navigation' } }, { screen: { moduleName: 'Options' } }],
		options: {
			// selectedIndex: 1,
		},
	},
};

const menu: Screen = { screen: { moduleName: 'Menu' } };

type DemoRootLayout = 'stack-drawer-tabs' | 'drawer-stack-tabs';

const demoRootLayout: DemoRootLayout = 'stack-drawer-tabs';

const drawerOptions = {
	maxDrawerWidth: 280,
	minDrawerMargin: 64,
};

function createDrawer(content: Tabs | Stack): Drawer {
	return {
		drawer: {
			children: [content, menu],
			options: drawerOptions,
		},
	};
}

function createStack(content: Drawer | Tabs): Stack {
	return {
		stack: {
			children: [content],
		},
	};
}

function createDemoRoot(layout: DemoRootLayout): Stack | Drawer {
	if (layout === 'drawer-stack-tabs') {
		return createDrawer(createStack(tabs));
	}

	return createStack(createDrawer(tabs));
}

// 激活 DeepLink，在 Navigation.setRoot 之前
Navigation.addRootLayoutUpdateListener(
	() => {
		DeepLink.deactivate();
		console.log('------------------------deactivate router');
	},
	() => {
		const prefix = 'hbd://';
		DeepLink.activate(prefix);
		console.log('------------------------activate router');
	},
);

// 设置 UI 层级
Navigation.setRoot(createDemoRoot(demoRootLayout));

// 设置导航拦截器
Navigation.addInterceptor(async (action, extras) => {
	console.info(`action:${action}`, extras);

	// const current = await Navigation.currentRoute()
	// if (current.moduleName === extras.to) {
	//   // 拦截跳转
	//   return true
	// }
	// // 不拦截任何操作
	return false;
});
