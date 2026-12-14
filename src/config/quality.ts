/**
 * Quality tiers (SPEC §8.2) and their budgets (SPEC §15).
 */

export type QualityTierId = 'low' | 'medium' | 'high' | 'ultra';

export interface QualityTier {
  readonly id: QualityTierId;
  /** Multiplies the rendering resolution before the pixel-ratio cap. */
  readonly resolutionScale: number;
  /** Highest device pixel ratio the renderer uses. */
  readonly pixelRatioCap: number;
  /** Live particle budget. */
  readonly particleBudget: number;
  /** MSAA on the main canvas. */
  readonly antialias: boolean;
  readonly bloom: 'none' | 'half' | 'full';
  readonly colorGrade: boolean;
  readonly chromaticAberration: boolean;
  readonly shockwave: boolean;
  readonly heatHaze: boolean;
  readonly extraLights: boolean;
  /** Low tier replaces the light map with a baked vignette. */
  readonly bakedVignetteOnly: boolean;
}

export const QUALITY_TIERS: Readonly<Record<QualityTierId, QualityTier>> = {
  low: {
    id: 'low',
    resolutionScale: 0.75,
    pixelRatioCap: 1,
    particleBudget: 1000,
    antialias: false,
    bloom: 'none',
    colorGrade: false,
    chromaticAberration: false,
    shockwave: false,
    heatHaze: false,
    extraLights: false,
    bakedVignetteOnly: true,
  },
  medium: {
    id: 'medium',
    resolutionScale: 1,
    pixelRatioCap: 1.5,
    particleBudget: 2000,
    antialias: false,
    bloom: 'half',
    colorGrade: false,
    chromaticAberration: false,
    shockwave: false,
    heatHaze: false,
    extraLights: false,
    bakedVignetteOnly: false,
  },
  high: {
    id: 'high',
    resolutionScale: 1,
    pixelRatioCap: 2,
    particleBudget: 4000,
    antialias: true,
    bloom: 'full',
    colorGrade: true,
    chromaticAberration: true,
    shockwave: true,
    heatHaze: false,
    extraLights: false,
    bakedVignetteOnly: false,
  },
  ultra: {
    id: 'ultra',
    resolutionScale: 1,
    pixelRatioCap: 2,
    particleBudget: 6000,
    antialias: true,
    bloom: 'full',
    colorGrade: true,
    chromaticAberration: true,
    shockwave: true,
    heatHaze: true,
    extraLights: true,
    bakedVignetteOnly: false,
  },
};

/** Auto mode starts at Medium on phones and High on desktop (SPEC §8.2). */
export function autoQualityTier(isPhone: boolean): QualityTierId {
  return isPhone ? 'medium' : 'high';
}

/** Rendering resolution for a tier on a screen with the given device pixel ratio. */
export function tierResolution(tier: QualityTier, devicePixelRatio: number): number {
  const dpr = Number.isFinite(devicePixelRatio) && devicePixelRatio > 0 ? devicePixelRatio : 1;
  return Math.min(dpr, tier.pixelRatioCap) * tier.resolutionScale;
}

/** Default frame-rate cap: 60 on phones for battery (SPEC §15), the display's own rate elsewhere. */
export function defaultFpsCap(isPhone: boolean): number {
  return isPhone ? 60 : 0;
}
