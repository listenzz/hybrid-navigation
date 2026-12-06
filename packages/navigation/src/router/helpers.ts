import Navigation from '../Navigation';
import type { DispatchResult, NavigationSnapshot, RouteInfo, RouteProcessContext } from '../Route';

export type RootSnapshotCheck =
	| { ok: true; snapshot: NavigationSnapshot }
	| { ok: false; result: DispatchResult };

export async function checkRootSnapshot(
	generation: number,
	isSuperseded?: () => boolean,
): Promise<RootSnapshotCheck> {
	const snapshot = await Navigation.navigationSnapshot();
	if (isSuperseded?.()) {
		return {
			ok: false,
			result: {
				ok: false,
				code: 'superseded',
				message: 'Superseded by a newer router.open call.',
			},
		};
	}
	if (snapshot.rootGeneration !== generation) {
		return {
			ok: false,
			result: {
				ok: false,
				code: 'superseded',
				message: 'Root layout changed during navigation.',
			},
		};
	}
	if (snapshot.layers.length > 1) {
		return {
			ok: false,
			result: {
				ok: false,
				code: 'covered',
				message: 'A new layer was presented during navigation.',
			},
		};
	}
	return { ok: true, snapshot };
}

export async function resolveProcessContext(
	context?: RouteProcessContext,
): Promise<{ ok: true; context: RouteProcessContext } | { ok: false; result: DispatchResult }> {
	if (context) {
		const check = await checkRootSnapshot(context.rootGeneration, context.isSuperseded);
		if (!check.ok) {
			return check;
		}
		return { ok: true, context };
	}
	const snapshot = await Navigation.navigationSnapshot();
	if (snapshot.layers.length > 1) {
		return {
			ok: false,
			result: {
				ok: false,
				code: 'covered',
				message: 'A new layer was presented during navigation.',
			},
		};
	}
	return {
		ok: true,
		context: {
			rootGeneration: snapshot.rootGeneration,
			isSuperseded: () => false,
		},
	};
}

export async function pushRouteChain(
	startSceneId: string,
	startModuleName: string,
	intermediateModules: string[],
	target: RouteInfo,
	context: RouteProcessContext,
): Promise<DispatchResult> {
	const finalAction =
		target.mode === 'present' ? 'present' : target.mode === 'modal' ? 'showModal' : 'push';

	let currentSceneId = startSceneId;
	let from = startModuleName;

	for (const dependency of intermediateModules) {
		const stepResult = await Navigation.dispatch(currentSceneId, 'push', {
			moduleName: dependency,
			from,
			to: dependency,
		});
		if (!stepResult.ok) {
			return stepResult;
		}
		const check = await checkRootSnapshot(context.rootGeneration, context.isSuperseded);
		if (!check.ok) {
			return check.result;
		}
		currentSceneId = stepResult.sceneId ?? check.snapshot.currentRoute?.sceneId ?? currentSceneId;
		from = dependency;
	}

	return await Navigation.dispatch(currentSceneId, finalAction, {
		moduleName: target.moduleName,
		props: target.props,
		options: target.options,
		from,
		to: target.moduleName,
	});
}
