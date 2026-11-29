import { EmitterSubscription, Linking } from 'react-native';
import { router } from './router';

class DeepLinkImpl {
	private active = 0;
	private uriPrefixes: string[] = [];
	private hasHandleInitialURL = false;
	private subscription: EmitterSubscription | null = null;

	activate(uriPrefix: string | string[]) {
		const prefixes = (Array.isArray(uriPrefix) ? uriPrefix : [uriPrefix]).filter(Boolean);
		if (prefixes.length === 0) {
			throw new Error('must pass `uriPrefix` when activate router.');
		}
		this.uriPrefixes = prefixes;
		if (this.active === 0) {
			if (!this.hasHandleInitialURL) {
				this.hasHandleInitialURL = true;
				Linking.getInitialURL()
					.then(url => {
						if (url && this.active > 0) {
							console.info(`deeplink:${url}`);
							const path = this.extractPath(url);
							if (path) {
								return router.open(path);
							}
						}
					})
					.catch(err => console.error('An error occurred', err));
			}
			this.subscription = Linking.addEventListener('url', this.handleLinking);
		}
		this.active++;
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
		console.info(`deeplink:${event.url}`);
		const path = this.extractPath(event.url);
		if (path) {
			router.open(path);
		}
	};
}

export const DeepLink = new DeepLinkImpl();
