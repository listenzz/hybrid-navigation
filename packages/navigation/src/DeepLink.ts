import { EmitterSubscription, Linking } from 'react-native';
import { router } from './router';

class DeepLinkImpl {
	private active = 0;
	private uriPrefixes: string[] = [];
	private hasCheckedInitialURL = false;
	private pendingInitialUrl: string | null = null;
	private subscription: EmitterSubscription | null = null;

	activate(uriPrefix: string | string[]) {
		const prefixes = (Array.isArray(uriPrefix) ? uriPrefix : [uriPrefix]).filter(Boolean);
		if (prefixes.length === 0) {
			throw new Error('must pass `uriPrefix` when activate router.');
		}
		this.uriPrefixes = [...prefixes].sort((a, b) => b.length - a.length);
		const wasInactive = this.active === 0;
		this.active++;
		if (wasInactive) {
			this.subscription = Linking.addEventListener('url', this.handleLinking);
			if (this.pendingInitialUrl) {
				const url = this.pendingInitialUrl;
				this.pendingInitialUrl = null;
				this.openUrl(url);
			} else if (!this.hasCheckedInitialURL) {
				this.hasCheckedInitialURL = true;
				Linking.getInitialURL()
					.then(url => {
						if (!url) {
							return;
						}
						if (this.active > 0) {
							return this.openUrl(url);
						}
						this.pendingInitialUrl = url;
					})
					.catch(err => {
						if (__DEV__) {
							console.error('An error occurred', err);
						}
					});
			}
		}
	}

	deactivate() {
		this.active--;
		if (this.active === 0) {
			if (this.subscription) {
				this.subscription.remove();
				this.subscription = null;
			}
		}

		if (this.active < 0) {
			this.active = 0;
		}
	}

	private openUrl(url: string) {
		if (__DEV__) {
			console.info(`deeplink:${url}`);
		}
		const path = this.extractPath(url);
		if (path) {
			return router.open(path).catch(err => {
				if (__DEV__) {
					console.error('An error occurred', err);
				}
			});
		}
	}

	private extractPath(url: string): string | null {
		const lowerUrl = url.toLowerCase();
		const matchedPrefix = this.uriPrefixes.find(prefix => {
			const lowerPrefix = prefix.toLowerCase();
			if (!lowerUrl.startsWith(lowerPrefix)) {
				return false;
			}
			if (lowerPrefix.endsWith('://') || lowerPrefix.endsWith('/')) {
				return true;
			}
			const nextChar = url[prefix.length];
			return (
				nextChar === undefined ||
				nextChar === '/' ||
				nextChar === '?' ||
				nextChar === '#'
			);
		});
		if (!matchedPrefix) {
			return null;
		}
		let path = url.slice(matchedPrefix.length);
		if (!path.startsWith('/')) {
			path = '/' + path;
		}
		return path;
	}

	private handleLinking = (event: { url: string }) => {
		this.openUrl(event.url);
	};
}

export const DeepLink = new DeepLinkImpl();
