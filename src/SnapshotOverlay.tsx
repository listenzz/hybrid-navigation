import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
	Alert,
	Animated,
	Dimensions,
	Easing,
	NativeModules,
	Platform,
	Pressable,
	ScrollView,
	StyleSheet,
	Text,
	TouchableOpacity,
	View,
} from 'react-native';
import Navigation, { NavigationSnapshot } from 'hybrid-navigation';
import { Overlay, OverlayZIndex, useOverlayMetrics } from '@sdcx/overlay';

import demoTheme from './Theme';
import { buildSnapshotHtml } from './snapshotHtml';

interface SnapshotBrowserNativeModule {
	openHtml(html: string): Promise<string>;
}

interface SourceCodeNativeModule {
	getConstants?: () => { scriptURL?: string };
}

const snapshotBrowser = NativeModules.SnapshotBrowser as SnapshotBrowserNativeModule | undefined;
const sourceCode = NativeModules.SourceCode as SourceCodeNativeModule | undefined;

const DESKTOP_VIEWER_PORT = 19840;
const DESKTOP_VIEWER_PATH = '/__snapshot-viewer/open';
const DESKTOP_TIMEOUT_MS = 800;

function getDesktopEndpoints(): string[] {
	const endpoints: string[] = [];
	const pushUnique = (url: string) => {
		if (!endpoints.includes(url)) {
			endpoints.push(url);
		}
	};

	const scriptURL = sourceCode?.getConstants?.()?.scriptURL;
	if (scriptURL) {
		const match = scriptURL.match(/^(https?:)\/\/([^/:]+)(?::(\d+))?/i);
		if (match) {
			const [, protocol, host, port] = match;
			const origin = port ? `${protocol}//${host}:${port}` : `${protocol}//${host}`;
			pushUnique(`${origin}${DESKTOP_VIEWER_PATH}`);
			pushUnique(`http://${host}:${DESKTOP_VIEWER_PORT}${DESKTOP_VIEWER_PATH}`);
		}
	}

	pushUnique(`http://127.0.0.1:${DESKTOP_VIEWER_PORT}${DESKTOP_VIEWER_PATH}`);
	if (Platform.OS === 'android') {
		pushUnique(`http://10.0.2.2:${DESKTOP_VIEWER_PORT}${DESKTOP_VIEWER_PATH}`);
	}

	return endpoints;
}

async function postSnapshotToDesktop(endpoint: string, body: string): Promise<boolean> {
	const controller = typeof AbortController !== 'undefined' ? new AbortController() : undefined;
	const timer = controller ? setTimeout(() => controller.abort(), DESKTOP_TIMEOUT_MS) : undefined;
	try {
		const res = await fetch(endpoint, {
			method: 'POST',
			headers: {
				'Content-Type': 'application/json',
			},
			body,
			signal: controller?.signal,
		});
		return res.ok;
	} catch {
		return false;
	} finally {
		if (timer !== undefined) {
			clearTimeout(timer);
		}
	}
}

async function tryOpenInDesktopBrowser(snapshot: NavigationSnapshot, capturedAt: string): Promise<boolean> {
	const body = JSON.stringify({ snapshot, capturedAt });
	const endpoints = getDesktopEndpoints();
	for (const endpoint of endpoints) {
		if (await postSnapshotToDesktop(endpoint, body)) {
			return true;
		}
	}
	return false;
}

const SNAPSHOT_OVERLAY_KEY = 'demo-navigation-snapshot';
const MONO_FONT = Platform.select({ ios: 'Menlo', android: 'monospace' });

const { colors, radius } = demoTheme;

const syntaxColors = {
	key: '#93C5FD',
	string: '#86EFAC',
	number: '#FDBA74',
	boolean: '#C4B5FD',
	nullValue: '#F87171',
	punctuation: '#94A3B8',
	caret: '#CBD5E1',
	summaryText: '#94A3B8',
	summaryBg: 'rgba(148, 163, 184, 0.16)',
	guide: 'rgba(148, 163, 184, 0.18)',
	rowPressed: 'rgba(148, 163, 184, 0.12)',
};

function isExpandable(value: unknown): value is Record<string, unknown> | unknown[] {
	return typeof value === 'object' && value !== null;
}

function formatTime(date: Date): string {
	const pad = (n: number) => String(n).padStart(2, '0');
	return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

interface JsonNodeProps {
	name?: string;
	value: unknown;
	path: string;
	isLast: boolean;
	collapsedPaths: ReadonlySet<string>;
	onToggle: (path: string) => void;
}

function renderPrimitive(value: unknown) {
	if (value === null) {
		return <Text style={styles.tokenNull}>null</Text>;
	}
	if (value === undefined) {
		return <Text style={styles.tokenNull}>undefined</Text>;
	}
	if (typeof value === 'string') {
		return <Text style={styles.tokenString}>{JSON.stringify(value)}</Text>;
	}
	if (typeof value === 'number') {
		return <Text style={styles.tokenNumber}>{String(value)}</Text>;
	}
	if (typeof value === 'boolean') {
		return <Text style={styles.tokenBoolean}>{String(value)}</Text>;
	}
	return <Text style={styles.tokenPunctuation}>{String(value)}</Text>;
}

function JsonNodeInner({
	name,
	value,
	path,
	isLast,
	collapsedPaths,
	onToggle,
}: JsonNodeProps) {
	const comma = isLast ? '' : ',';

	if (!isExpandable(value)) {
		return (
			<View style={styles.jsonLeafRow}>
				<View style={styles.caretSpacer} />
				<Text selectable style={styles.codeLine}>
					{name !== undefined ? (
						<>
							<Text style={styles.tokenKey}>{JSON.stringify(name)}</Text>
							<Text style={styles.tokenPunctuation}>: </Text>
						</>
					) : null}
					{renderPrimitive(value)}
					{comma ? <Text style={styles.tokenPunctuation}>{comma}</Text> : null}
				</Text>
			</View>
		);
	}

	const isArray = Array.isArray(value);
	const entries: Array<[string | undefined, unknown, string]> = isArray
		? value.map((item, index) => [undefined, item, `${path}[${index}]`])
		: Object.entries(value).map(([k, v]) => [k, v, `${path}.${k}`]);

	const openBrace = isArray ? '[' : '{';
	const closeBrace = isArray ? ']' : '}';
	const count = entries.length;

	if (count === 0) {
		return (
			<View style={styles.jsonLeafRow}>
				<View style={styles.caretSpacer} />
				<Text selectable style={styles.codeLine}>
					{name !== undefined ? (
						<>
							<Text style={styles.tokenKey}>{JSON.stringify(name)}</Text>
							<Text style={styles.tokenPunctuation}>: </Text>
						</>
					) : null}
					<Text style={styles.tokenPunctuation}>
						{openBrace}
						{closeBrace}
						{comma}
					</Text>
				</Text>
			</View>
		);
	}

	const collapsed = collapsedPaths.has(path);
	const summaryLabel = isArray
		? `${count} ${count === 1 ? 'item' : 'items'}`
		: `${count} ${count === 1 ? 'key' : 'keys'}`;

	return (
		<View>
			<Pressable
				onPress={() => onToggle(path)}
				style={({ pressed }) => [styles.jsonBranchRow, pressed && styles.jsonBranchRowPressed]}
				accessibilityRole="button"
				accessibilityState={{ expanded: !collapsed }}
			>
				<Text style={styles.caret}>{collapsed ? '▸' : '▾'}</Text>
				<Text style={styles.codeLine}>
					{name !== undefined ? (
						<>
							<Text style={styles.tokenKey}>{JSON.stringify(name)}</Text>
							<Text style={styles.tokenPunctuation}>: </Text>
						</>
					) : null}
					<Text style={styles.tokenPunctuation}>{openBrace}</Text>
				</Text>
				{collapsed ? (
					<>
						<View style={styles.summaryPill}>
							<Text style={styles.summaryText}>{summaryLabel}</Text>
						</View>
						<Text style={styles.tokenPunctuation}>
							{closeBrace}
							{comma}
						</Text>
					</>
				) : null}
			</Pressable>

			{!collapsed ? (
				<View style={styles.childrenBlock}>
					{entries.map(([childKey, childValue, childPath], index) => (
						<JsonNode
							key={childPath}
							name={childKey}
							value={childValue}
							path={childPath}
							isLast={index === entries.length - 1}
							collapsedPaths={collapsedPaths}
							onToggle={onToggle}
						/>
					))}
				</View>
			) : null}

			{!collapsed ? (
				<View style={styles.jsonLeafRow}>
					<View style={styles.caretSpacer} />
					<Text style={styles.tokenPunctuation}>
						{closeBrace}
						{comma}
					</Text>
				</View>
			) : null}
		</View>
	);
}

const JsonNode = React.memo(JsonNodeInner);

interface SnapshotOverlayProps {
	initialSnapshot: NavigationSnapshot;
	capturedAt: string;
	onBindClose: (closeFn: (() => void) | null) => void;
}

function SnapshotOverlayContent({
	initialSnapshot,
	capturedAt,
	onBindClose,
}: SnapshotOverlayProps) {
	const { frame, insets } = useOverlayMetrics();
	const [snapshot, setSnapshot] = useState<NavigationSnapshot>(initialSnapshot);
	const [timestamp, setTimestamp] = useState<string>(capturedAt);
	const [collapsedPaths, setCollapsedPaths] = useState<Set<string>>(() => new Set());
	const [browserStatus, setBrowserStatus] = useState<'idle' | 'opening' | 'desktop'>('idle');

	const anim = useRef(new Animated.Value(0)).current;
	const closingRef = useRef(false);
	const statusTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

	useEffect(() => {
		return () => {
			if (statusTimerRef.current !== null) {
				clearTimeout(statusTimerRef.current);
			}
		};
	}, []);

	useEffect(() => {
		setSnapshot(initialSnapshot);
		setTimestamp(capturedAt);
	}, [initialSnapshot, capturedAt]);

	useEffect(() => {
		Animated.timing(anim, {
			toValue: 1,
			duration: 220,
			easing: Easing.out(Easing.cubic),
			useNativeDriver: true,
		}).start();
	}, [anim]);

	const requestClose = useCallback(() => {
		if (closingRef.current) {
			return;
		}
		closingRef.current = true;
		Animated.timing(anim, {
			toValue: 0,
			duration: 180,
			easing: Easing.in(Easing.cubic),
			useNativeDriver: true,
		}).start(() => {
			Overlay.hide(SNAPSHOT_OVERLAY_KEY);
		});
	}, [anim]);

	useEffect(() => {
		onBindClose(requestClose);
		return () => {
			onBindClose(null);
		};
	}, [onBindClose, requestClose]);

	const handleToggle = useCallback((path: string) => {
		setCollapsedPaths(prev => {
			const next = new Set(prev);
			if (next.has(path)) {
				next.delete(path);
			} else {
				next.add(path);
			}
			return next;
		});
	}, []);

	const handleOpenInBrowser = useCallback(async () => {
		if (browserStatus === 'opening') {
			return;
		}
		setBrowserStatus('opening');

		try {
			const openedOnDesktop = await tryOpenInDesktopBrowser(snapshot, timestamp);
			if (openedOnDesktop) {
				setBrowserStatus('desktop');
				if (statusTimerRef.current !== null) {
					clearTimeout(statusTimerRef.current);
				}
				statusTimerRef.current = setTimeout(() => {
					setBrowserStatus('idle');
				}, 1500);
				return;
			}

			if (!snapshotBrowser?.openHtml) {
				setBrowserStatus('idle');
				Alert.alert(
					'Browser preview unavailable',
					'Desktop viewer is unreachable and SnapshotBrowser native module is not linked.',
				);
				return;
			}

			await snapshotBrowser.openHtml(buildSnapshotHtml(snapshot, timestamp));
			setBrowserStatus('idle');
		} catch (error) {
			setBrowserStatus('idle');
			const message = error instanceof Error ? error.message : String(error);
			Alert.alert('Unable to open browser', message);
		}
	}, [browserStatus, snapshot, timestamp]);

	const currentRoute = snapshot.currentRoute;
	const routeSummary = currentRoute
		? `${currentRoute.moduleName} (${currentRoute.mode})`
		: 'none';
	const viewportHeight = frame.height > 0 ? frame.height : Dimensions.get('window').height;
	const sheetHeight = Math.max(
		320,
		Math.min(viewportHeight - insets.top - 52, Math.round(viewportHeight * 0.82)),
	);

	const sheetTranslateY = anim.interpolate({
		inputRange: [0, 1],
		outputRange: [48, 0],
	});

	return (
		<View style={styles.root}>
			<Animated.View style={[styles.backdrop, { opacity: anim }]}>
				<Pressable
					style={StyleSheet.absoluteFill}
					onPress={requestClose}
					accessibilityLabel="Dismiss navigation snapshot"
				/>
			</Animated.View>

			<Animated.View
				style={[
					styles.sheet,
					{
						height: sheetHeight,
						paddingBottom: Math.max(insets.bottom, 14),
						opacity: anim,
						transform: [{ translateY: sheetTranslateY }],
					},
				]}
			>
				<View style={styles.handleBar}>
					<View style={styles.handle} />
				</View>

				<View style={styles.header}>
					<View style={styles.headerTitles}>
						<Text style={styles.title}>Navigation Snapshot</Text>
						<Text style={styles.subtitle}>Captured at {timestamp}</Text>
					</View>
					<View style={styles.headerActions}>
						<TouchableOpacity
							onPress={handleOpenInBrowser}
							activeOpacity={0.75}
							disabled={browserStatus === 'opening'}
							accessibilityRole="button"
							accessibilityLabel="Open in browser"
							style={styles.browserButton}
						>
							<Text style={styles.browserButtonText}>
								{browserStatus === 'desktop'
									? 'Opened'
									: browserStatus === 'opening'
									? 'Opening…'
									: 'Browser'}
							</Text>
						</TouchableOpacity>
						<TouchableOpacity
							onPress={requestClose}
							activeOpacity={0.7}
							accessibilityRole="button"
							accessibilityLabel="Close"
							style={styles.closeButton}
						>
							<Text style={styles.closeButtonText}>✕</Text>
						</TouchableOpacity>
					</View>
				</View>

				<View style={styles.metaBar}>
					<View style={styles.chip}>
						<Text style={styles.chipLabel}>Gen</Text>
						<Text style={styles.chipValue}>{snapshot.rootGeneration}</Text>
					</View>
					<View style={styles.chip}>
						<Text style={styles.chipLabel}>Route</Text>
						<Text style={styles.chipValue} numberOfLines={1}>
							{routeSummary}
						</Text>
					</View>
					<View style={styles.chip}>
						<Text style={styles.chipLabel}>Layers</Text>
						<Text style={styles.chipValue}>{snapshot.layers.length}</Text>
					</View>
				</View>

				<View style={styles.codeContainer}>
					<ScrollView
						style={styles.verticalScroll}
						contentContainerStyle={styles.verticalScrollContent}
						nestedScrollEnabled
					>
						<ScrollView
							horizontal
							showsHorizontalScrollIndicator
							nestedScrollEnabled
							contentContainerStyle={styles.horizontalScrollContent}
						>
							<JsonNode
								value={snapshot}
								path="$"
								isLast
								collapsedPaths={collapsedPaths}
								onToggle={handleToggle}
							/>
						</ScrollView>
					</ScrollView>
				</View>
			</Animated.View>
		</View>
	);
}

let activeCloseHandler: (() => void) | null = null;

function bindCloseHandler(fn: (() => void) | null) {
	activeCloseHandler = fn;
}

export async function showNavigationSnapshotOverlay(): Promise<NavigationSnapshot> {
	const snapshot = await Navigation.navigationSnapshot();
	console.log(JSON.stringify(snapshot, null, 2));

	Overlay.show(
		<SnapshotOverlayContent
			initialSnapshot={snapshot}
			capturedAt={formatTime(new Date())}
			onBindClose={bindCloseHandler}
		/>,
		{
			key: SNAPSHOT_OVERLAY_KEY,
			passThroughTouches: false,
			zIndex: OverlayZIndex.BLOCKING,
			interceptBack: true,
			onHardwareBackPress: () => {
				if (activeCloseHandler) {
					activeCloseHandler();
				} else {
					Overlay.hide(SNAPSHOT_OVERLAY_KEY);
				}
			},
		},
	);

	return snapshot;
}

const styles = StyleSheet.create({
	root: {
		flex: 1,
		justifyContent: 'flex-end',
	},
	backdrop: {
		position: 'absolute',
		top: 0,
		right: 0,
		bottom: 0,
		left: 0,
		backgroundColor: colors.backdrop,
	},
	sheet: {
		backgroundColor: colors.surface,
		borderTopLeftRadius: 20,
		borderTopRightRadius: 20,
		paddingHorizontal: 16,
		overflow: 'hidden',
	},
	handleBar: {
		alignItems: 'center',
		paddingTop: 10,
		paddingBottom: 6,
	},
	handle: {
		width: 36,
		height: 4,
		borderRadius: 2,
		backgroundColor: colors.chevron,
	},
	header: {
		flexDirection: 'row',
		alignItems: 'center',
		justifyContent: 'space-between',
		paddingTop: 4,
		paddingBottom: 10,
	},
	headerTitles: {
		flex: 1,
		marginRight: 12,
	},
	title: {
		color: colors.textStrong,
		fontSize: 17,
		fontWeight: '700',
		letterSpacing: -0.2,
	},
	subtitle: {
		color: colors.textMuted,
		fontSize: 12,
		marginTop: 2,
		fontVariant: ['tabular-nums'],
	},
	headerActions: {
		flexDirection: 'row',
		alignItems: 'center',
	},
	browserButton: {
		height: 30,
		paddingHorizontal: 11,
		borderRadius: 15,
		backgroundColor: colors.primaryMuted,
		alignItems: 'center',
		justifyContent: 'center',
		marginRight: 8,
	},
	browserButtonText: {
		color: colors.primary,
		fontSize: 12,
		fontWeight: '600',
	},
	closeButton: {
		width: 30,
		height: 30,
		borderRadius: 15,
		backgroundColor: colors.surfaceSoft,
		alignItems: 'center',
		justifyContent: 'center',
	},
	closeButtonText: {
		color: colors.textMuted,
		fontSize: 13,
		fontWeight: '600',
	},
	metaBar: {
		flexDirection: 'row',
		flexWrap: 'wrap',
		marginBottom: 8,
	},
	chip: {
		flexDirection: 'row',
		alignItems: 'center',
		backgroundColor: colors.background,
		borderWidth: StyleSheet.hairlineWidth,
		borderColor: colors.border,
		borderRadius: 8,
		paddingHorizontal: 9,
		paddingVertical: 5,
		marginRight: 8,
		marginBottom: 6,
		maxWidth: '100%',
	},
	chipLabel: {
		color: colors.textSubtle,
		fontSize: 11.5,
		fontWeight: '600',
	},
	chipValue: {
		color: colors.text,
		fontSize: 11.5,
		fontWeight: '600',
		marginLeft: 5,
		fontVariant: ['tabular-nums'],
	},
	codeContainer: {
		flex: 1,
		backgroundColor: colors.dark,
		borderRadius: radius.md,
		overflow: 'hidden',
	},
	verticalScroll: {
		flex: 1,
	},
	verticalScrollContent: {
		paddingVertical: 10,
	},
	horizontalScrollContent: {
		paddingHorizontal: 10,
		minWidth: '100%',
	},
	jsonLeafRow: {
		flexDirection: 'row',
		alignItems: 'center',
		minHeight: 22,
		paddingVertical: 1,
		paddingHorizontal: 4,
	},
	jsonBranchRow: {
		flexDirection: 'row',
		alignItems: 'center',
		minHeight: 24,
		paddingVertical: 2,
		paddingHorizontal: 4,
		borderRadius: 5,
	},
	jsonBranchRowPressed: {
		backgroundColor: syntaxColors.rowPressed,
	},
	caret: {
		width: 14,
		color: syntaxColors.caret,
		fontSize: 11,
		textAlign: 'center',
		marginRight: 2,
	},
	caretSpacer: {
		width: 16,
	},
	childrenBlock: {
		marginLeft: 10,
		paddingLeft: 10,
		borderLeftWidth: StyleSheet.hairlineWidth,
		borderLeftColor: syntaxColors.guide,
	},
	codeLine: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		lineHeight: 18,
	},
	tokenKey: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		color: syntaxColors.key,
	},
	tokenString: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		color: syntaxColors.string,
	},
	tokenNumber: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		color: syntaxColors.number,
	},
	tokenBoolean: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		color: syntaxColors.boolean,
	},
	tokenNull: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		color: syntaxColors.nullValue,
	},
	tokenPunctuation: {
		fontFamily: MONO_FONT,
		fontSize: 12,
		color: syntaxColors.punctuation,
	},
	summaryPill: {
		backgroundColor: syntaxColors.summaryBg,
		borderRadius: 5,
		paddingHorizontal: 6,
		paddingVertical: 1,
		marginHorizontal: 5,
	},
	summaryText: {
		fontFamily: MONO_FONT,
		fontSize: 11,
		color: syntaxColors.summaryText,
	},
});
