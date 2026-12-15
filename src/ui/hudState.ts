/**
 * Fills the spell HUD state each frame from the world and the input (no allocation): icons,
 * cooldown fractions, ultimate meter, key glyphs for the active device, touch button positions.
 */

import { SPELL_SLOTS } from '../config/controls';
import { COOLDOWN_SLOTS, SKILL_COOLDOWN, type World } from '../sim/world';
import { secondsToTicks, TUNING } from '../content/tuning';
import type { InputDevice } from '../input/types';
import type { TouchButtons } from '../input/touchButtons';
import type { SpellArt } from '../render/bake/spellArt';
import type { SpellHudState } from '../render/spellHud';
import { HUD_SLOTS } from '../render/spellHud';
import { t } from './i18n';

export function createHudState(buttons: TouchButtons): SpellHudState {
  return {
    device: 'keyboardMouse',
    icons: Array.from({ length: HUD_SLOTS }, () => null),
    cooldown: Array.from({ length: HUD_SLOTS }, () => 0),
    ultimateActive: false,
    keys: Array.from({ length: HUD_SLOTS }, () => ''),
    safeBottom: 0,
    spells: buttons.spells,
    ultimate: buttons.ultimate,
    cancelZone: buttons.cancelZone,
    aimingSpell: -1,
    cancelHover: false,
  };
}

const KEYS: Readonly<Record<'keyboardMouse' | 'gamepad', readonly string[]>> = {
  keyboardMouse: ['Q', 'E', 'R', '', 'F'],
  gamepad: ['X', 'Y', 'B', 'LT', 'RB'],
};

export function updateHudState(
  s: SpellHudState,
  world: World,
  slot: number,
  device: InputDevice,
  buttons: TouchButtons,
  art: SpellArt,
  safeBottom: number,
): void {
  const loadout = world.playerLoadout[slot];
  s.device = device;
  s.safeBottom = safeBottom;
  for (let k = 0; k < 3; k++) {
    if (k >= SPELL_SLOTS) {
      s.icons[k] = null;
      s.cooldown[k] = 0;
      continue;
    }
    const spell = loadout.spells[k];
    s.icons[k] = art.icons[spell.id] ?? null;
    s.cooldown[k] =
      world.cooldowns[slot * COOLDOWN_SLOTS + k] / Math.max(1, secondsToTicks(spell.cooldownS));
    buttons.spellCooldown[k] = s.cooldown[k];
  }
  const skill = loadout.weapon.skill;
  s.icons[3] = skill ? (art.icons[skill.id] ?? null) : null;
  s.cooldown[3] = skill
    ? world.cooldowns[slot * COOLDOWN_SLOTS + SKILL_COOLDOWN] /
      Math.max(1, secondsToTicks(skill.cooldownS))
    : 0;
  s.icons[4] = art.icons[loadout.ultimate.id] ?? null;
  s.cooldown[4] = 1 - world.ultimate[slot] / TUNING.ultimate.max;
  s.ultimateActive = world.tempest[slot] > 0;
  buttons.ultimateFill = 1 - s.cooldown[4];
  buttons.ultimateActive = s.ultimateActive;
  s.aimingSpell = buttons.aimingSpell;
  s.cancelHover = buttons.cancelHover;
  if (device !== 'touch') {
    const keys = KEYS[device];
    for (let k = 0; k < HUD_SLOTS; k++)
      s.keys[k] = k === 3 && device === 'keyboardMouse' ? t('key.rightClick') : keys[k];
  }
}
