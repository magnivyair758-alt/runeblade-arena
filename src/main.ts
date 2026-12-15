/**
 * Boot: language, renderer, world, input and the fixed-step loop. Phase 0 runs the movement
 * sandbox in the Training Sanctum; the app state machine (menus, modes) grows from here in Phase 5.
 */

import './ui/styles.css';
import { AudioEngine } from './audio/engine';
import { GameAudio } from './audio/gameAudio';
import { MAX_CATCH_UP_TICKS, VIEW_HEIGHT, VIEW_WIDTH } from './config/constants';
import { autoQualityTier, defaultFpsCap, QUALITY_TIERS } from './config/quality';
import { TRAINING_SANCTUM } from './content/arenas';
import { secondsToTicks, TICK_MS, TUNING } from './content/tuning';
import { FrameStats } from './core/frameStats';
import { createInputFrame } from './core/inputFrame';
import { FixedStepLoop } from './core/loop';
import { RafDriver } from './core/raf';
import { createAimTargets } from './input/aimAssist';
import { InputManager } from './input/inputManager';
import { detectDevice } from './platform/device';
import { Haptics } from './platform/haptics';
import { readSafeArea } from './platform/safeArea';
import { loadSetting } from './platform/storage';
import { installTouchDefenses } from './platform/touchDefense';
import { GameRenderer, type ScreenPoint } from './render/gameRenderer';
import { createRenderApp, type RenderApp } from './render/renderApp';
import { createViewportFit, fitView } from './render/viewport';
import { stepWorld } from './sim/step';
import { spawnArenaDummies, spawnPlayerFighter, World } from './sim/world';
import { TRAINING_LOADOUTS } from './content/loadouts';
import { createHudState, updateHudState } from './ui/hudState';
import { LoadoutButton } from './ui/loadoutButton';
import { Session } from './game/session';
import { RunPhase } from './sim/runState';
import { VersusPhase } from './sim/versusState';
import { SimEventType } from './sim/events';
import { updateMusic } from './game/musicScene';
import { MusicPlayer } from './audio/music/player';
import { Menu, type ModeId } from './ui/menu';
import { DifficultyChip } from './ui/difficultyChip';
import { RunUi } from './ui/runUi';
import { loadSettings, SettingsPanel } from './ui/settings';
import { VersusUi } from './ui/versusUi';
import { detectLanguage, onLanguageChange, setLanguage, t } from './ui/i18n';
import { Shell } from './ui/shell';
import { UpdateButton } from './ui/updateButton';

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

  const audio = new AudioEngine();
  const audioReady = audio.renderAll();
  const music = new MusicPlayer(audio);
  const unlockAudio = (): void => {
    audio.unlock();
  };
  for (const type of ['pointerdown', 'keydown', 'touchend'] as const) {
    window.addEventListener(type, unlockAudio, { capture: true, passive: true });
  }
  const haptics = new Haptics();
  shell.onUiClick = () => {
    audio.play('uiClick');
  };
  const updateButton = UpdateButton.create(() => {
    audio.play('uiClick');
  });
  if (updateButton) {
    shell.addCornerButton(updateButton.element);
    void updateButton.checkQuietly();
  }

  const world = new World({ seed: SANDBOX_SEED, arena: TRAINING_SANCTUM, training: true });
  spawnPlayerFighter(world, 0);
  spawnArenaDummies(world);
  const session = new Session(world);
  const loadoutButton = new LoadoutButton(
    TRAINING_LOADOUTS,
    (loadout) => {
      session.setLoadout(loadout);
    },
    () => {
      audio.play('uiClick');
    },
  );
  shell.addCornerButton(loadoutButton.element);
  const game = new GameRenderer(render, world, floorResolution(render.resolution), tier);
  const aimTargets = createAimTargets(world.actors.capacity);

  const aimOrigin: ScreenPoint = { x: 0, y: 0 };
  const input = new InputManager({
    element: appRoot,
    tuning: TUNING.input,
    initialDevice: device.touchPrimary ? 'touch' : 'keyboardMouse',
    getAimOrigin: () => game.localAimOrigin(aimOrigin),
    getAimTargets: () => aimTargets,
    now: () => performance.now(),
  });
  input.aimAssist = { ...TUNING.aimAssist };
  input.attach();

  const insets = { top: 0, right: 0, bottom: 0, left: 0 };
  const layout = (w: number, h: number): void => {
    game.layout(w, h);
    readSafeArea(insets);
    input.touch.buttons.layout(w, h, insets.right, insets.bottom);
  };
  layout(render.app.screen.width, render.app.screen.height);
  render.app.renderer.on('resize', layout);

  const screenPoint: ScreenPoint = { x: 0, y: 0 };
  const panOf = (x: number, y: number): number => {
    const p = game.worldToScreen(x, y, screenPoint);
    return ((p.x / Math.max(1, game.fit.screenW)) * 2 - 1) * 0.7;
  };
  const sounds = new GameAudio(audio, haptics, world, panOf, (ms, strong, weak) => {
    input.gamepad.rumble(ms, strong, weak);
  });
  sounds.duck = () => {
    music.duck();
  };
  game.onFootstep = (screenX) => {
    sounds.footstep(((screenX / Math.max(1, game.fit.screenW)) * 2 - 1) * 0.7);
  };
  const dashCooldownTicks = secondsToTicks(TUNING.dash.cooldownS);
  const hud = createHudState(input.touch.buttons);

  /** Positions of everything the local fighter can target, for smart aim and aim assist. */
  const refreshAimTargets = (): void => {
    const a = world.actors;
    const me = world.playerActor[0];
    aimTargets.count = 0;
    if (me < 0) return;
    aimTargets.x = a.x[me];
    aimTargets.y = a.y[me];
    for (let i = 0; i < a.highWater; i++) {
      if (i === me || a.alive[i] !== 1 || a.team[i] === a.team[me]) continue;
      aimTargets.xs[aimTargets.count] = a.x[i];
      aimTargets.ys[aimTargets.count] = a.y[i];
      aimTargets.count++;
    }
  };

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

  const frames = [createInputFrame(), createInputFrame(), createInputFrame(), createInputFrame()];
  const playSound = (): void => {
    audio.play('uiClick');
  };
  const startMode = (mode: ModeId): void => {
    session.start(mode);
    game.interpolation.capture(world.actors);
    runUi.reset();
    versusUi.reset();
    undockLoadout();
  };
  /** The loadout chip sits in the menu while it is open, and in the corner only in Training. */
  const undockLoadout = (): void => {
    loadoutButton.element.hidden = session.mode !== 'training';
    shell.addCornerButton(loadoutButton.element);
  };
  const menu = new Menu(uiRoot, startMode, undockLoadout, playSound);
  const openMenu = (canResume: boolean): void => {
    loadoutButton.element.hidden = false;
    menu.dock(loadoutButton.element);
    menu.show(canResume);
  };
  const difficultyChip = new DifficultyChip((level) => {
    session.difficulty = level;
  }, playSound);
  menu.dock(difficultyChip.element);
  const settingsPanel = new SettingsPanel(
    uiRoot,
    loadSettings(),
    (s) => {
      audio.setBusVolume('music', s.music);
      audio.setBusVolume('sfx', s.sfx);
      audio.setBusVolume('ui', s.sfx);
      game.shake.strength = s.shake;
      haptics.enabled = s.haptics;
    },
    playSound,
  );
  const settingsChip = document.createElement('button');
  settingsChip.type = 'button';
  settingsChip.className = 'chip';
  settingsChip.dataset.uiControl = '';
  settingsChip.dataset.testid = 'settings-button';
  const labelSettingsChip = (): void => {
    settingsChip.textContent = t('settings.open');
  };
  labelSettingsChip();
  onLanguageChange(labelSettingsChip);
  settingsChip.addEventListener('click', () => {
    playSound();
    settingsPanel.show();
  });
  menu.dock(settingsChip);
  // A Menu chip for touch and mouse (Escape does the same on a keyboard).
  const menuChip = document.createElement('button');
  menuChip.type = 'button';
  menuChip.className = 'chip menu-chip';
  menuChip.dataset.uiControl = '';
  menuChip.dataset.testid = 'menu-button';
  const labelMenuChip = (): void => {
    menuChip.textContent = t('menu.open');
  };
  labelMenuChip();
  onLanguageChange(labelMenuChip);
  menuChip.addEventListener('click', () => {
    playSound();
    openMenu(true);
  });
  shell.addCornerButton(menuChip);
  const runUi = new RunUi(
    uiRoot,
    (bits) => {
      input.pulse(bits);
    },
    () => {
      startMode(session.mode);
    },
    () => {
      openMenu(false);
    },
    playSound,
  );
  const versusUi = new VersusUi(
    uiRoot,
    () => {
      startMode('battleground');
    },
    () => {
      openMenu(false);
    },
    playSound,
  );
  window.addEventListener('keydown', (e) => {
    if (e.code !== 'Escape') return;
    if (settingsPanel.isOpen) {
      settingsPanel.hide();
      return;
    }
    if (menu.isOpen) {
      menu.hide();
      undockLoadout();
    } else openMenu(true);
  });
  const stats = new FrameStats();
  const mouse: ScreenPoint = { x: 0, y: 0 };

  /** Real time left of the last-kill slow motion (counted in frames, so test hooks stay exact). */
  let slowMoLeftMs = 0;
  const loop = new FixedStepLoop({
    stepMs: TICK_MS,
    maxCatchUpTicks: MAX_CATCH_UP_TICKS,
    onTick: () => {
      const start = performance.now();
      // The menu pauses the game behind it.
      if (menu.isOpen) return;
      game.interpolation.capture(world.actors);
      refreshAimTargets();
      input.sample(world.tick, frames[0]);
      session.fillInputs(frames);
      stepWorld(world, frames);
      const events = world.events;
      for (let k = 0; k < events.count; k++) {
        const e = events.items[k];
        game.handleEvent(e);
        sounds.handleEvent(e);
        // The last blow of a round, a room or the boss plays in slow motion (SPEC §8.1 camera).
        if (
          (e.type === SimEventType.VersusPhase && e.amount === VersusPhase.RoundEnd) ||
          (e.type === SimEventType.RunPhase &&
            (e.amount === RunPhase.Clear || e.amount === RunPhase.Victory))
        )
          slowMoLeftMs = TUNING.camera.slowMoS * 1000;
      }
      stats.recordTick(performance.now() - start);
    },
    onRender: (alpha, frameMs, now) => {
      slowMoLeftMs = Math.max(0, slowMoLeftMs - frameMs);
      loop.timeScale = slowMoLeftMs > 0 ? TUNING.camera.slowMoScale : 1;
      const start = performance.now();
      const useMouse = input.activeDevice === 'keyboardMouse' && input.mouse.hasPosition;
      if (useMouse) {
        mouse.x = input.mouse.x;
        mouse.y = input.mouse.y;
      }
      const me = world.playerActor[0];
      input.touch.buttons.guardShown = world.playerWeapon[0].guard === true;
      input.touch.buttons.dashCooldown =
        me >= 0 ? world.actors.dashCooldown[me] / dashCooldownTicks : 0;
      updateHudState(
        hud,
        world,
        0,
        input.activeDevice,
        input.touch.buttons,
        game.spellArt,
        insets.bottom,
      );
      game.draw({
        alpha,
        nowMs: now,
        frameMs,
        device: input.activeDevice,
        joystick: input.touch.joystick,
        buttons: input.touch.buttons,
        mouse: useMouse ? mouse : null,
        hud,
        aim: input.touch.buttons,
      });
      runUi.update(world, 0, session.mode === 'gauntlet', input.activeDevice, game.hurtFlash, now);
      versusUi.update(world, 0, session.mode === 'battleground', now);
      updateMusic(music, world, session.mode, menu.isOpen);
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
    audio.setHidden(document.hidden);
    if (document.hidden) {
      raf.stop();
    } else {
      loop.reset();
      raf.start();
    }
  });

  await audioReady;
  raf.start();
  shell.setLoading(false);
  // A link may name a mode (?mode=gauntlet); otherwise the menu opens over Training.
  const asked = new URLSearchParams(location.search).get('mode');
  if (asked === 'training' || asked === 'gauntlet' || asked === 'battleground') {
    startMode(asked);
  } else {
    startMode('training');
    openMenu(false);
  }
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
      audio,
      loadoutButton,
      startMode,
      music,
    });
  }
  document.documentElement.dataset.ready = 'true';
}

void boot();
