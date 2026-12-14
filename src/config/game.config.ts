/**
 * Project configuration (SPEC §0). These settings drive every other decision; change them only here.
 */

export type Theme = 'both' | 'blades' | 'sorcery';
export type Platform = 'phone' | 'tablet' | 'desktop';
export type Delivery = 'web' | 'installable-pwa' | 'android-app' | 'ios-app' | 'desktop-app';
export type LanguageCode = 'en' | 'he';

export interface GameConfig {
  readonly title: string;
  readonly theme: Theme;
  readonly view: string;
  readonly playersLocal: { readonly min: number; readonly max: number };
  readonly playersOnline: { readonly min: number; readonly max: number };
  readonly platforms: readonly Platform[];
  readonly delivery: readonly Delivery[];
  readonly languages: readonly LanguageCode[];
  readonly price: 'free';
  readonly contentRating: string;
  readonly artStyle: string;
  readonly targetFps: { readonly phone: number; readonly desktopMax: number };
}

export const GAME_CONFIG: GameConfig = {
  title: 'Runeblade Arena',
  theme: 'both',
  view: 'top-down 2D with a slight 3/4 tilt',
  playersLocal: { min: 1, max: 4 },
  playersOnline: { min: 2, max: 4 },
  platforms: ['phone', 'tablet', 'desktop'],
  delivery: ['web', 'installable-pwa', 'android-app', 'ios-app', 'desktop-app'],
  languages: ['en', 'he'],
  price: 'free',
  contentRating: 'stylized fantasy combat, no blood or gore (about PEGI 7 / ESRB E10+)',
  artStyle: 'Luminous Arcana: dark worlds, glowing magic, everything drawn in code',
  targetFps: { phone: 60, desktopMax: 144 },
};
