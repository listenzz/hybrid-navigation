import React, { useEffect } from 'react';
import type { HasTypedRoutes, InitialMetrics, RouteName, RoutePropsOf } from './Route';
import { Navigator, NavigationContext } from './Navigator';
import NativeNavigation from './NativeNavigation';

export type NavigationProps<Name extends RouteName = RouteName> = (HasTypedRoutes extends true
	? RoutePropsOf<Name>
	: Record<string, any>) & {
	navigator: Navigator<Name>;
	initialMetrics?: InitialMetrics;
	tabBarInset?: number;
	sceneId: string;
};

interface NativeProps {
	sceneId: string;
}

function getDisplayName(WrappedComponent: React.ComponentType<any>) {
	return WrappedComponent.displayName || WrappedComponent.name || 'Component';
}

export function withNavigation(moduleName: string) {
	return function (WrappedComponent: React.ComponentType<any>) {
		const FC = React.forwardRef(
			(props: NativeProps, ref: React.Ref<React.ComponentType<any>>) => {
				const { sceneId } = props;

				const navigator = Navigator.of(sceneId);
				if (navigator.moduleName === undefined) {
					navigator.moduleName = moduleName;
				}

				useEffect(() => {
					NativeNavigation.signalFirstRenderComplete(sceneId);
				}, [sceneId]);

				const injected = {
					navigator,
				};

				return (
					<NavigationContext.Provider value={navigator}>
						<WrappedComponent ref={ref} {...props} {...injected} />
					</NavigationContext.Provider>
				);
			},
		);

		FC.displayName = `withNavigation(${getDisplayName(WrappedComponent)})`;
		return FC;
	};
}
