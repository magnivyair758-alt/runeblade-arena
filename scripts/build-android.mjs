#!/usr/bin/env node
/**
 * Builds the Android APK (SPEC §12.2): web build, Capacitor sync, Gradle assembleDebug, then copies
 * the APK to dist-android/. Needs a JDK 21 and the Android SDK (ANDROID_HOME), as Android Studio
 * installs them; GitHub Actions runners have both.
 *
 *   npm run build:android        the game as players get it
 *   npm run build:android:test   adds the debug overlay (FPS and timings) for device testing
 */

import { spawnSync } from 'node:child_process';
import { copyFileSync, existsSync, mkdirSync, readFileSync } from 'node:fs';

const test = process.argv.includes('--test');
const windows = process.platform === 'win32';

function run(command, args, options = {}) {
  const result = spawnSync(command, args, { stdio: 'inherit', shell: windows, ...options });
  if (result.status !== 0) {
    console.error(`\n${command} ${args.join(' ')} failed.`);
    process.exit(result.status ?? 1);
  }
}

run('npx', ['vite', 'build', ...(test ? ['--mode', 'debug', '--outDir', 'dist'] : [])]);
run('npx', ['cap', 'sync', 'android']);
run(windows ? 'gradlew.bat' : './gradlew', ['assembleDebug', '--no-daemon'], { cwd: 'android' });

const apk = 'android/app/build/outputs/apk/debug/app-debug.apk';
if (!existsSync(apk)) {
  console.error(`Gradle finished but ${apk} is missing.`);
  process.exit(1);
}
const { version } = JSON.parse(readFileSync('package.json', 'utf8'));
mkdirSync('dist-android', { recursive: true });
const out = `dist-android/RunebladeArena-${version}${test ? '-test' : ''}.apk`;
copyFileSync(apk, out);
console.log(`\nAPK ready: ${out}`);
