// @ts-check
import js from '@eslint/js';
import { defineConfig } from 'eslint/config';
import globals from 'globals';
import tseslint from 'typescript-eslint';

/** Browser-only or time-dependent globals that the pure simulation must never touch. */
const SIM_FORBIDDEN_GLOBALS = [
  'window',
  'document',
  'navigator',
  'performance',
  'requestAnimationFrame',
  'setTimeout',
  'setInterval',
  'Date',
  'localStorage',
  'indexedDB',
  'AudioContext',
  'console',
].map((name) => ({
  name,
  message: 'src/sim is pure: no DOM, timers, wall clock or logging (SPEC §14.2 invariant 1).',
}));

/** Math functions whose results can differ between JS engines, plus the unseeded RNG. */
const SIM_FORBIDDEN_MATH = [
  'random',
  'sin',
  'cos',
  'tan',
  'asin',
  'acos',
  'atan',
  'atan2',
  'exp',
  'expm1',
  'log',
  'log1p',
  'log2',
  'log10',
  'pow',
  'cbrt',
  'sinh',
  'cosh',
  'tanh',
  'hypot',
].map((property) => ({
  object: 'Math',
  property,
  message:
    'Use core/rng (seeded) or core/dmath (deterministic trig) in src/sim; engine Math may differ across devices.',
}));

export default defineConfig(
  {
    ignores: [
      'dist/**',
      'dist-debug/**',
      'dist-preview/**',
      'node_modules/**',
      'shots/**',
      'test-results/**',
      'playwright-report/**',
      'coverage/**',
      'android/**',
      'dist-android/**',
    ],
  },
  js.configs.recommended,
  tseslint.configs.strictTypeChecked,
  {
    languageOptions: {
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
    },
    rules: {
      '@typescript-eslint/no-explicit-any': 'error',
      '@typescript-eslint/consistent-type-imports': 'error',
      '@typescript-eslint/restrict-template-expressions': ['error', { allowNumber: true }],
      '@typescript-eslint/no-unused-vars': [
        'error',
        { argsIgnorePattern: '^_', varsIgnorePattern: '^_' },
      ],
      'no-console': ['error', { allow: ['warn', 'error', 'info'] }],
      eqeqeq: ['error', 'always'],
    },
  },
  {
    files: ['src/**/*.ts'],
    languageOptions: { globals: globals.browser },
    rules: {
      'max-lines': ['error', { max: 400, skipBlankLines: true, skipComments: true }],
      'no-restricted-globals': [
        'error',
        { name: 'process', message: 'Browser code: use import.meta.env instead of process.' },
      ],
    },
  },
  {
    files: ['src/sim/**/*.ts', 'src/content/**/*.ts'],
    rules: {
      'no-restricted-globals': ['error', ...SIM_FORBIDDEN_GLOBALS],
      'no-restricted-properties': ['error', ...SIM_FORBIDDEN_MATH],
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: [
                'pixi.js',
                'pixi.js/*',
                '**/render/**',
                '**/ui/**',
                '**/input/**',
                '**/audio/**',
                '**/net/**',
                '**/platform/**',
                '**/debug/**',
                '**/modes/**',
              ],
              message:
                'src/sim and src/content are pure and may import only core/, config/, content/ and sim/.',
            },
          ],
        },
      ],
    },
  },
  {
    files: ['tests/**/*.ts', 'e2e/**/*.ts', 'tools/**/*.ts', '*.config.ts'],
    languageOptions: { globals: globals.node },
  },
  {
    files: ['**/*.js', '**/*.mjs'],
    extends: [tseslint.configs.disableTypeChecked],
    languageOptions: { globals: globals.node },
    rules: { 'no-console': 'off' },
  },
  {
    // Playwright scripts: callbacks passed to page.evaluate run in the browser.
    files: ['scripts/**/*.mjs'],
    languageOptions: { globals: { ...globals.node, ...globals.browser } },
  },
);
