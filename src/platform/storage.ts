/**
 * Settings storage on localStorage. Storage can be missing or throw (private modes, sandboxed
 * frames, full quota), so every call degrades to "not saved" instead of failing.
 */

const PREFIX = 'runeblade:';

export function loadSetting(key: string): string | null {
  try {
    return window.localStorage.getItem(PREFIX + key);
  } catch {
    return null;
  }
}

export function saveSetting(key: string, value: string): void {
  try {
    window.localStorage.setItem(PREFIX + key, value);
  } catch {
    // Not saved; the game keeps working with the in-memory value.
  }
}
