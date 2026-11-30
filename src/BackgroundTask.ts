import { NativeModules, NativeEventEmitter } from 'react-native';

interface Constants {
	BACKGROUND_TASK_EVENT: string;
}

interface BackgroundTaskInterface {
	addListener(eventType: string): void;
	removeListeners(count: number): void;
	getConstants(): Constants;
	scheduleTask(): void;
}

const BackgroundTask: BackgroundTaskInterface = NativeModules.BackgroundTask;
const EventEmitter: NativeEventEmitter = new NativeEventEmitter(BackgroundTask);

export { EventEmitter };
export default BackgroundTask;
