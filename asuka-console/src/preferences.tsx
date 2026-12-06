import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';

export type DateNotation = 'bce_ce' | 'bc_ad' | 'iso';
export type MatrixDefaultMode = 'reduced' | 'raw';

export interface AsukaPreferences {
  dateNotation: DateNotation;
  defaultMatrixMode: MatrixDefaultMode;
  reduceMotion: boolean;
  developerQueryDrawer: boolean;
}

export const DEFAULT_PREFERENCES: AsukaPreferences = {
  dateNotation: 'bce_ce',
  defaultMatrixMode: 'reduced',
  reduceMotion: false,
  developerQueryDrawer: false,
};

const STORAGE_KEY = 'asuka.preferences.v2';

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v);
}

export function parseStoredPreferences(raw: unknown): AsukaPreferences {
  if (!isRecord(raw)) {
    return DEFAULT_PREFERENCES;
  }
  const dateNotation: DateNotation =
    raw.dateNotation === 'bce_ce' || raw.dateNotation === 'bc_ad' || raw.dateNotation === 'iso'
      ? raw.dateNotation
      : DEFAULT_PREFERENCES.dateNotation;
  const defaultMatrixMode: MatrixDefaultMode =
    raw.defaultMatrixMode === 'reduced' || raw.defaultMatrixMode === 'raw'
      ? raw.defaultMatrixMode
      : DEFAULT_PREFERENCES.defaultMatrixMode;
  const reduceMotion =
    typeof raw.reduceMotion === 'boolean' ? raw.reduceMotion : DEFAULT_PREFERENCES.reduceMotion;
  const developerQueryDrawer =
    typeof raw.developerQueryDrawer === 'boolean'
      ? raw.developerQueryDrawer
      : DEFAULT_PREFERENCES.developerQueryDrawer;

  return {
    dateNotation,
    defaultMatrixMode,
    reduceMotion,
    developerQueryDrawer,
  };
}

function loadPreferences(): AsukaPreferences {
  try {
    const text = window.localStorage.getItem(STORAGE_KEY);
    if (!text) return DEFAULT_PREFERENCES;
    return parseStoredPreferences(JSON.parse(text));
  } catch {
    return DEFAULT_PREFERENCES;
  }
}

function savePreferences(prefs: AsukaPreferences): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    return;
  }
}

interface PreferencesContextValue {
  preferences: AsukaPreferences;
  updatePreferences: (patch: Partial<AsukaPreferences>) => void;
  resetPreferences: () => void;
}

const PreferencesContext = createContext<PreferencesContextValue | null>(null);

export function PreferencesProvider({ children }: { children: ReactNode }) {
  const [preferences, setPreferences] = useState<AsukaPreferences>(() => loadPreferences());

  const updatePreferences = useCallback((patch: Partial<AsukaPreferences>) => {
    setPreferences((prev) => {
      const next = parseStoredPreferences({ ...prev, ...patch });
      savePreferences(next);
      return next;
    });
  }, []);

  const resetPreferences = useCallback(() => {
    setPreferences(DEFAULT_PREFERENCES);
    savePreferences(DEFAULT_PREFERENCES);
  }, []);

  const value = useMemo(
    () => ({ preferences, updatePreferences, resetPreferences }),
    [preferences, updatePreferences, resetPreferences],
  );

  return <PreferencesContext.Provider value={value}>{children}</PreferencesContext.Provider>;
}

export function usePreferences(): PreferencesContextValue {
  const ctx = useContext(PreferencesContext);
  if (!ctx) {
    throw new Error('usePreferences must be used within PreferencesProvider');
  }
  return ctx;
}

