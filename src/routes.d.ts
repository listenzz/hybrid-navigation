import type { ScreenRoute } from 'hybrid-navigation';

declare module 'hybrid-navigation' {
	interface NavigationParamList {
		Navigation: ScreenRoute<{ popToId?: string }, { backId?: string }>;
		Result: ScreenRoute<Record<never, never>, { text?: string }>;
		Options: ScreenRoute;
		Menu: ScreenRoute;
		LeaveGuard: ScreenRoute;
		PassOptions: ScreenRoute;
		Noninteractive: ScreenRoute;
		StatusBarHidden: ScreenRoute;
		TopBarStyle: ScreenRoute<{ who?: string }>;
		ReactModal: ScreenRoute<Record<never, never>, { text?: string; backId?: string }>;
		Landscape: ScreenRoute;
	}
}
