/**
 * Checks GitHub for a newer Android test build and installs it through the native AppUpdater
 * plugin (android/.../AppUpdaterPlugin.java). Android only: the web build is always current.
 */

import { Capacitor, registerPlugin, type PluginListenerHandle } from '@capacitor/core';
import { UPDATES } from '../config/updates';

interface AppUpdaterPlugin {
  info(): Promise<{ versionCode: number; versionName: string; canInstall: boolean }>;
  install(options: { url: string }): Promise<void>;
  addListener(
    event: 'progress',
    listener: (p: { percent: number }) => void,
  ): Promise<PluginListenerHandle>;
}

const AppUpdater = registerPlugin<AppUpdaterPlugin>('AppUpdater');

export interface Release {
  build: number;
  url: string;
}

export type InstallResult = 'started' | 'permission';

/** True inside the Android app. */
export function updatesSupported(): boolean {
  return Capacitor.getPlatform() === 'android';
}

/** The newest release in a GitHub releases list that carries an APK, or null. Pure. */
export function newestRelease(list: unknown): Release | null {
  if (!Array.isArray(list)) return null;
  let best: Release | null = null;
  for (const entry of list as unknown[]) {
    if (typeof entry !== 'object' || entry === null) continue;
    const {
      tag_name: tag,
      draft,
      assets,
    } = entry as { tag_name?: unknown; draft?: unknown; assets?: unknown };
    if (typeof tag !== 'string' || draft === true || !Array.isArray(assets)) continue;
    const match = UPDATES.tagPattern.exec(tag);
    if (!match) continue;
    const build = Number(match[1]);
    const apk = (assets as unknown[])
      .map((a) =>
        typeof a === 'object' && a !== null
          ? (a as { browser_download_url?: unknown }).browser_download_url
          : null,
      )
      .find(
        (u): u is string =>
          typeof u === 'string' && u.startsWith(UPDATES.downloadPrefix) && u.endsWith('.apk'),
      );
    if (!apk) continue;
    if (!best || build > best.build) best = { build, url: apk };
  }
  return best;
}

/** The CI build number of the installed app. */
export async function installedBuild(): Promise<number> {
  const info = await AppUpdater.info();
  return info.versionCode % UPDATES.buildModulo;
}

/** A release newer than the installed app, or null when it is current. Throws when offline. */
export async function findUpdate(): Promise<Release | null> {
  const controller = new AbortController();
  const timer = setTimeout(() => {
    controller.abort();
  }, UPDATES.checkTimeoutMs);
  try {
    const response = await fetch(UPDATES.releasesApi, {
      signal: controller.signal,
      headers: { Accept: 'application/vnd.github+json' },
      cache: 'no-store',
    });
    if (!response.ok) throw new Error(`HTTP ${String(response.status)}`);
    const release = newestRelease(await response.json());
    const current = await installedBuild();
    return release && release.build > current ? release : null;
  } finally {
    clearTimeout(timer);
  }
}

/**
 * Downloads the APK and opens Android's installer. Resolves 'permission' when Android first has
 * to allow this app to install updates (the settings screen opens; tap Update again after).
 */
export async function installUpdate(
  release: Release,
  onProgress: (percent: number) => void,
): Promise<InstallResult> {
  const handle = await AppUpdater.addListener('progress', (p) => {
    onProgress(p.percent);
  });
  try {
    await AppUpdater.install({ url: release.url });
    return 'started';
  } catch (error) {
    if ((error as { code?: unknown }).code === 'PERMISSION') return 'permission';
    throw error;
  } finally {
    void handle.remove();
  }
}
