import { describe, expect, it } from 'vitest';
import { newestRelease } from '../../src/platform/updater';

const base = 'https://github.com/magnivyair758-alt/runeblade-arena/releases/download/';
const release = (build: number, extra: Record<string, unknown> = {}): Record<string, unknown> => ({
  tag_name: `android-build-${String(build)}`,
  draft: false,
  assets: [
    { browser_download_url: `${base}android-build-${String(build)}/RunebladeArena-0.1.0-test.apk` },
  ],
  ...extra,
});

describe('newestRelease', () => {
  it('picks the highest build that carries an APK', () => {
    const r = newestRelease([release(3), release(12), release(7)]);
    expect(r?.build).toBe(12);
    expect(r?.url).toContain('android-build-12/');
  });

  it('skips drafts, other tags, releases without an APK and foreign hosts', () => {
    expect(
      newestRelease([
        release(20, { draft: true }),
        release(21, { tag_name: 'v2.0.0' }),
        release(22, { assets: [{ browser_download_url: `${base}x/notes.txt` }] }),
        release(23, { assets: [{ browser_download_url: 'https://example.com/evil.apk' }] }),
        release(4),
      ])?.build,
    ).toBe(4);
  });

  it('returns null for anything that is not a release list', () => {
    expect(newestRelease(null)).toBeNull();
    expect(newestRelease({ message: 'API rate limit exceeded' })).toBeNull();
    expect(newestRelease([])).toBeNull();
  });
});
