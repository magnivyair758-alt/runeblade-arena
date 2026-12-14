/**
 * In-app updates for the Android test builds (DECISIONS D-025): where releases are listed and
 * which download addresses the app trusts. The native plugin repeats the download prefix.
 */

export const UPDATES = {
  releasesApi:
    'https://api.github.com/repos/magnivyair758-alt/runeblade-arena/releases?per_page=10',
  downloadPrefix: 'https://github.com/magnivyair758-alt/runeblade-arena/releases/download/',
  tagPattern: /^android-build-(\d+)$/,
  /** Version codes are version x 1000 + CI build number (android/app/build.gradle). */
  buildModulo: 1000,
  checkTimeoutMs: 10_000,
  /** How long a status message stays on the button before it returns to "Update". */
  messageMs: 4000,
} as const;
