/**
 * Boot: language, renderer, world, input and the fixed-step loop. Phase 0 runs the movement
 * sandbox in the Training Sanctum; the app state machine (menus, modes) grows from here in Phase 5.
 */

import './ui/styles.css';
import { MAX_CATCH_UP_TICKS, VIEW_HEIGHT, VIEW_WIDTH } from './config/constants';
import { autoQualityTier, defaultFpsCap, QUALITY_TIERS } from './config/quality';
import { TRAINING_SANCTUM } from './content/arenas';
import { TICK_MS, TUNING } from './content/tuning';
import { FrameStats } from './core/frameStats';
import { createInputFrame } from './core/inputFrame';
import { FixedStepLoop } from './core/loop';
import { RafDriver } from './core/raf';
import { InputManager } from './input/inputManager';
import { detectDevice } from './platform/device';
import { loadSetting } from './platform/storage';
import { installTouchDefenses } from './platform/touchDefense';
import { GameRenderer, type ScreenPoint } from './render/gameRenderer';
import { createRenderApp, type RenderApp } from './render/renderApp';
import { createViewportFit, fitView } from './render/viewport';
import { stepWorld } from './sim/step';
import { spawnPlayerFighter, World } from './sim/world';
import { detectLanguage, setLanguage } from './ui/i18n';
import { Shell } from './ui/shell';

/** Seed of the Phase 0 sandbox world. */
const SANDBOX_SEED = 0x5eed;

function byId(id: string): HTMLElement {
  const node = document.getElementById(id);
  if (!node) throw new Error(`#${id} is missing from index.html`);
  return node;
}

/** Pixels per world unit for the floor bake: sharp on this screen, never wasteful. */
function floorResolution(renderResolution: number): number {
  const fit = fitView(
    window.innerWidth,
    window.innerHeight,
    VIEW_WIDTH,
    VIEW_HEIGHT,
    createViewportFit(),
  );
  const ideal = fit.scale * renderResolution;
  return Math.min(1, Math.max(0.5, Math.ceil(ideal * 4) / 4));
}

async function boot(): Promise<void> {
  const appRoot = byId('app');
  const uiRoot = byId('ui');
  appRoot.tabIndex = -1;

  setLanguage(
    detectLanguage({
      search: location.search,
      hash: location.hash,
      saved: loadSetting('lang'),
      browser: navigator.languages.length > 0 ? navigator.languages : [navigator.language],
    }),
  );
  const device = detectDevice();
  const shell = new Shell(uiRoot, device.touchPrimary ? 'touch' : 'keyboardMouse');
  shell.setLoading(true);
  installTouchDefenses(appRoot);

  if (__CSP_SAFE__) await import('pixi.js/unsafe-eval');

  const tier = QUALITY_TIERS[autoQualityTier(device.isPhone)];
  let render: RenderApp;
  try {
    render = await createRenderApp(byId('stage'), tier);
  } catch (error) {
    console.error('[boot] renderer failed to start', error);
    shell.showFatal('boot.error');
    return;
  }

  const world = new World({ seed: SANDBOX_SEED, arena: TRAINING_SANCTUM });
  spawnPlayerFighter(world, 0);
  const game = new GameRenderer(render, world, floorResolution(render.resolution));
  game.layout(render.app.screen.width, render.app.screen.height);
  render.app.renderer.on('resize', (w: number, h: number) => {
    game.layout(w, h);
  });

  const aimOrigin: ScreenPoint = { x: 0, y: 0 };
  const input = new InputManager({
    element: appRoot,
    tuning: TUNING.input,
    initialDevice: device.touchPrimary ? 'touch' : 'keyboardMouse',
    getAimOrigin: () => game.localAimOrigin(aimOrigin),
    now: () => performance.now(),
  });
  input.attach();

  const updateFocusHint = (): void => {
    shell.setFocusHint(
      !device.touchPrimary && input.activeDevice === 'keyboardMouse' && !document.hasFocus(),
    );
  };
  input.onDeviceChange((next) => {
    shell.setDevice(next);
    updateFocusHint();
  });
  window.addEventListener('focus', updateFocusHint);
  window.addEventListener('blur', updateFocusHint);

  const frames = [createInputFrame()];
  const stats = new FrameStats();
  const mouse: ScreenPoint = { x: 0, y: 0 };

  const loop = new FixedStepLoop({
    stepMs: TICK_MS,
    maxCatchUpTicks: MAX_CATCH_UP_TICKS,
    onTick: () => {
      const start = performance.now();
      game.interpolation.capture(world.actors);
      input.sample(world.tick, frames[0]);
      stepWorld(world, frames);
      stats.recordTick(performance.now() - start);
    },
    onRender: (alpha, frameMs, now) => {
      const start = performance.now();
      const useMouse = input.activeDevice === 'keyboardMouse' && input.mouse.hasPosition;
      if (useMouse) {
        mouse.x = input.mouse.x;
        mouse.y = input.mouse.y;
      }
      game.draw({
        alpha,
        nowMs: now,
        frameMs,
        device: input.activeDevice,
        joystick: input.touch.joystick,
        mouse: useMouse ? mouse : null,
      });
      render.app.render();
      const moving = frames[0].moveX !== 0 || frames[0].moveY !== 0;
      shell.notePlayerMoving(moving ? frameMs / 1000 : 0);
      stats.recordFrame(now, frameMs, performance.now() - start, loop.lastReport.droppedMs);
    },
  });
  loop.maxFps = defaultFpsCap(device.isPhone);
  const raf = new RafDriver((now) => loop.advance(now));

  // Render nothing while the page is hidden; resume without a catch-up burst (SPEC §15 battery).
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      raf.stop();
    } else {
      loop.reset();
      raf.start();
    }
  });

  raf.start();
  shell.setLoading(false);
  updateFocusHint();

  if (__DEBUG__) {
    const { installDebugTools } = await import('./debug/install');
    installDebugTools({
      world,
      game,
      render,
      input,
      loop,
      raf,
      stats,
      frames,
      tier,
      device,
      shell,
    });
  }
  document.documentElement.dataset.ready = 'true';
}

void boot();
