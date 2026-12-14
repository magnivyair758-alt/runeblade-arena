/**
 * PixiJS setup and the layer stack (SPEC §7.5 draw order): floor, decals, shadows, ground glow,
 * actors (y-sorted), projectiles, additive effects; then screen-space frame and HUD.
 */

import { Application, Container } from 'pixi.js';
import { tierResolution, type QualityTier } from '../config/quality';

export interface Layers {
  /** Camera-transformed world; a render group, so panning costs one matrix. */
  readonly world: Container;
  readonly floor: Container;
  readonly decals: Container;
  readonly shadows: Container;
  /** Additive light on the ground: rings, light pools, glowing floor runes. */
  readonly groundGlow: Container;
  /** Fighters, enemies and props, sorted by their y each frame. */
  readonly actors: Container;
  readonly projectiles: Container;
  /** Additive particles, trails and glows above the actors. */
  readonly fxAdd: Container;
  /** In-world text above everything: damage numbers, reaction popups. */
  readonly worldUi: Container;
  /** Screen space: vignette and the decorative border around the view. */
  readonly screen: Container;
  /** Screen space: HUD and touch controls. */
  readonly hud: Container;
}

export interface RenderApp {
  readonly app: Application;
  readonly layers: Layers;
  /** Resolution the renderer runs at (device pixels per CSS px). */
  readonly resolution: number;
  /** WebGL context losses seen so far (PixiJS restores the context and re-uploads textures). */
  contextLosses: number;
}

function layer(label: string, blendMode?: 'add'): Container {
  const c = new Container({ label });
  if (blendMode) c.blendMode = blendMode;
  return c;
}

/** Creates the renderer inside `host`. The caller drives frames with app.render(). */
export async function createRenderApp(host: HTMLElement, tier: QualityTier): Promise<RenderApp> {
  const app = new Application();
  const resolution = tierResolution(tier, window.devicePixelRatio);
  await app.init({
    resizeTo: window,
    background: 0x07060d,
    antialias: tier.antialias,
    autoDensity: true,
    resolution,
    autoStart: false,
    preference: 'webgl',
    powerPreference: 'high-performance',
    eventMode: 'none',
    eventFeatures: { move: false, globalMove: false, click: false, wheel: false },
  });
  host.appendChild(app.canvas);
  app.canvas.setAttribute('aria-hidden', 'true');

  const world = new Container({ label: 'world', isRenderGroup: true });
  const layers: Layers = {
    world,
    floor: layer('floor'),
    decals: layer('decals'),
    shadows: layer('shadows'),
    groundGlow: layer('groundGlow', 'add'),
    actors: layer('actors'),
    projectiles: layer('projectiles'),
    fxAdd: layer('fxAdd', 'add'),
    worldUi: layer('worldUi'),
    screen: layer('screen'),
    hud: layer('hud'),
  };
  layers.actors.sortableChildren = true;
  world.addChild(
    layers.floor,
    layers.decals,
    layers.shadows,
    layers.groundGlow,
    layers.actors,
    layers.projectiles,
    layers.fxAdd,
    layers.worldUi,
  );
  app.stage.addChild(world, layers.screen, layers.hud);

  const render: RenderApp = { app, layers, resolution, contextLosses: 0 };
  app.canvas.addEventListener('webglcontextlost', () => {
    render.contextLosses++;
    console.info('[render] WebGL context lost; waiting for the browser to restore it');
  });
  app.canvas.addEventListener('webglcontextrestored', () => {
    console.info('[render] WebGL context restored');
  });
  return render;
}
