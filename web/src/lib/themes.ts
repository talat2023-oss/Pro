export type ThemePresetKey =
  | 'ROYAL_NAVY'
  | 'EMERALD_EXECUTIVE'
  | 'GOLDEN_OBSIDIAN'
  | 'CRIMSON_RUBY'
  | 'OCEAN_CYAN'
  | 'VIOLET_PULSE';

export interface AppThemePreset {
  key: ThemePresetKey;
  titleAr: string;
  titleEn: string;
  swatchPrimary: string;
  swatchAccent: string;
  heroGradient: string;
  light: {
    primary: string;
    onPrimary: string;
    secondary: string;
    onSecondary: string;
    tertiary: string;
    bg: string;
    surface: string;
    surfaceVariant: string;
    border: string;
    textMain: string;
    textMuted: string;
  };
  dark: {
    primary: string;
    onPrimary: string;
    secondary: string;
    onSecondary: string;
    tertiary: string;
    bg: string;
    surface: string;
    surfaceVariant: string;
    border: string;
    textMain: string;
    textMuted: string;
  };
}

export const THEME_PRESETS: AppThemePreset[] = [
  {
    key: 'ROYAL_NAVY',
    titleAr: 'كحلي ملكي',
    titleEn: 'Royal Navy',
    swatchPrimary: '#0F2C59',
    swatchAccent: '#0D9488',
    heroGradient: 'linear-gradient(135deg, #091B3A 0%, #0F2C59 50%, #1D4ED8 100%)',
    light: {
      primary: '#132238',
      onPrimary: '#FFFFFF',
      secondary: '#4F46E5',
      onSecondary: '#FFFFFF',
      tertiary: '#0D9488',
      bg: '#F3F6FA',
      surface: '#FFFFFF',
      surfaceVariant: '#E8EEF6',
      border: '#DCE4F0',
      textMain: '#0F172A',
      textMuted: '#475569'
    },
    dark: {
      primary: '#818CF8',
      onPrimary: '#0A1424',
      secondary: '#2DD4BF',
      onSecondary: '#042F2E',
      tertiary: '#34D399',
      bg: '#090E1A',
      surface: '#111A2C',
      surfaceVariant: '#1B2740',
      border: '#2A3B5E',
      textMain: '#F1F5F9',
      textMuted: '#B8C7DC'
    }
  },
  {
    key: 'EMERALD_EXECUTIVE',
    titleAr: 'زمردي تنفيذي',
    titleEn: 'Emerald Pro',
    swatchPrimary: '#065F46',
    swatchAccent: '#10B981',
    heroGradient: 'linear-gradient(135deg, #022C22 0%, #065F46 50%, #0D9488 100%)',
    light: {
      primary: '#065F46',
      onPrimary: '#FFFFFF',
      secondary: '#0D9488',
      onSecondary: '#FFFFFF',
      tertiary: '#047857',
      bg: '#F3FAF7',
      surface: '#FFFFFF',
      surfaceVariant: '#E2F2EB',
      border: '#C5DDD3',
      textMain: '#0B251C',
      textMuted: '#355449'
    },
    dark: {
      primary: '#34D399',
      onPrimary: '#022C22',
      secondary: '#2DD4BF',
      onSecondary: '#042F2E',
      tertiary: '#6EE7B7',
      bg: '#081410',
      surface: '#0F201A',
      surfaceVariant: '#183128',
      border: '#2B5344',
      textMain: '#E6F4EE',
      textMuted: '#B7D8CA'
    }
  },
  {
    key: 'GOLDEN_OBSIDIAN',
    titleAr: 'ذهبي كلاسيكي',
    titleEn: 'Royal Gold',
    swatchPrimary: '#1E293B',
    swatchAccent: '#D97706',
    heroGradient: 'linear-gradient(135deg, #111827 0%, #292524 50%, #B45309 100%)',
    light: {
      primary: '#292524',
      onPrimary: '#FFFFFF',
      secondary: '#B45309',
      onSecondary: '#FFFFFF',
      tertiary: '#0F766E',
      bg: '#FAF8F5',
      surface: '#FFFFFF',
      surfaceVariant: '#F3EFE8',
      border: '#E2DCD1',
      textMain: '#1C1917',
      textMuted: '#4B4641'
    },
    dark: {
      primary: '#FBBF24',
      onPrimary: '#271702',
      secondary: '#F59E0B',
      onSecondary: '#271702',
      tertiary: '#2DD4BF',
      bg: '#121110',
      surface: '#1C1A17',
      surfaceVariant: '#2B2722',
      border: '#463F36',
      textMain: '#F5F2EB',
      textMuted: '#D6CFC2'
    }
  },
  {
    key: 'CRIMSON_RUBY',
    titleAr: 'ياقوتي عميق',
    titleEn: 'Crimson Ruby',
    swatchPrimary: '#881337',
    swatchAccent: '#E11D48',
    heroGradient: 'linear-gradient(135deg, #4C0519 0%, #881337 50%, #BE123C 100%)',
    light: {
      primary: '#881337',
      onPrimary: '#FFFFFF',
      secondary: '#E11D48',
      onSecondary: '#FFFFFF',
      tertiary: '#0F766E',
      bg: '#FFF8F9',
      surface: '#FFFFFF',
      surfaceVariant: '#F9EBEF',
      border: '#E9CED6',
      textMain: '#2B0B14',
      textMuted: '#5C333F'
    },
    dark: {
      primary: '#FB7185',
      onPrimary: '#3F0615',
      secondary: '#FDA4AF',
      onSecondary: '#4C0519',
      tertiary: '#2DD4BF',
      bg: '#160B0E',
      surface: '#221116',
      surfaceVariant: '#341A22',
      border: '#572C39',
      textMain: '#FAEBEF',
      textMuted: '#E6C2CC'
    }
  },
  {
    key: 'OCEAN_CYAN',
    titleAr: 'فيروزي حديث',
    titleEn: 'Ocean Teal',
    swatchPrimary: '#0E7490',
    swatchAccent: '#0284C7',
    heroGradient: 'linear-gradient(135deg, #083344 0%, #0E7490 50%, #0284C7 100%)',
    light: {
      primary: '#0E7490',
      onPrimary: '#FFFFFF',
      secondary: '#0284C7',
      onSecondary: '#FFFFFF',
      tertiary: '#0D9488',
      bg: '#F2FAFC',
      surface: '#FFFFFF',
      surfaceVariant: '#E1F1F6',
      border: '#C4DDE6',
      textMain: '#0B2530',
      textMuted: '#345562'
    },
    dark: {
      primary: '#38BDF8',
      onPrimary: '#082F49',
      secondary: '#22D3EE',
      onSecondary: '#083344',
      tertiary: '#34D399',
      bg: '#07131A',
      surface: '#0D1E28',
      surfaceVariant: '#16303F',
      border: '#274E64',
      textMain: '#E6F4FA',
      textMuted: '#B4D6E6'
    }
  },
  {
    key: 'VIOLET_PULSE',
    titleAr: 'بنفسجي تقني',
    titleEn: 'Modern Violet',
    swatchPrimary: '#4C1D95',
    swatchAccent: '#8B5CF6',
    heroGradient: 'linear-gradient(135deg, #2E1065 0%, #4C1D95 50%, #7C3AED 100%)',
    light: {
      primary: '#5B21B6',
      onPrimary: '#FFFFFF',
      secondary: '#7C3AED',
      onSecondary: '#FFFFFF',
      tertiary: '#0D9488',
      bg: '#F8F6FD',
      surface: '#FFFFFF',
      surfaceVariant: '#EDE8F8',
      border: '#D9D0EB',
      textMain: '#1E1338',
      textMuted: '#4C3E69'
    },
    dark: {
      primary: '#A78BFA',
      onPrimary: '#220A4D',
      secondary: '#C4B5FD',
      onSecondary: '#2E1065',
      tertiary: '#2DD4BF',
      bg: '#100C1C',
      surface: '#1A142B',
      surfaceVariant: '#292042',
      border: '#44376C',
      textMain: '#F0ECFA',
      textMuted: '#CFC4EA'
    }
  }
];

export type AppIconKey = 'DEFAULT' | 'EMERALD' | 'GOLD' | 'CRIMSON' | 'CYAN' | 'VIOLET';

export interface AppIconPreset {
  key: AppIconKey;
  titleAr: string;
  titleEn: string;
  bgStart: string;
  bgEnd: string;
  fgColor: string;
  roundedClass: string;
  shape: 'CHECK' | 'CALENDAR' | 'CROWN' | 'SHIELD' | 'RING' | 'HEX';
}

export const APP_ICON_PRESETS: AppIconPreset[] = [
  {
    key: 'DEFAULT',
    titleAr: 'كحلي ملكي',
    titleEn: 'Royal Navy',
    bgStart: '#0F1E36',
    bgEnd: '#1D4ED8',
    fgColor: '#FFFFFF',
    roundedClass: 'rounded-xl',
    shape: 'CHECK'
  },
  {
    key: 'EMERALD',
    titleAr: 'زمردي تنفيذي',
    titleEn: 'Emerald',
    bgStart: '#022C22',
    bgEnd: '#0D9488',
    fgColor: '#FFFFFF',
    roundedClass: 'rounded-2xl',
    shape: 'CALENDAR'
  },
  {
    key: 'GOLD',
    titleAr: 'ذهبي فاخر',
    titleEn: 'Royal Gold',
    bgStart: '#18181B',
    bgEnd: '#92400E',
    fgColor: '#FDE68A',
    roundedClass: 'rounded-xl',
    shape: 'CROWN'
  },
  {
    key: 'CRIMSON',
    titleAr: 'ياقوتي عميق',
    titleEn: 'Ruby Shield',
    bgStart: '#4C0519',
    bgEnd: '#E11D48',
    fgColor: '#FFFFFF',
    roundedClass: 'rounded-2xl',
    shape: 'SHIELD'
  },
  {
    key: 'CYAN',
    titleAr: 'فيروزي حديث',
    titleEn: 'Ocean Ring',
    bgStart: '#083344',
    bgEnd: '#0284C7',
    fgColor: '#E0F2FE',
    roundedClass: 'rounded-full',
    shape: 'RING'
  },
  {
    key: 'VIOLET',
    titleAr: 'بنفسجي تقني',
    titleEn: 'Violet Tech',
    bgStart: '#2E1065',
    bgEnd: '#7C3AED',
    fgColor: '#F3E8FF',
    roundedClass: 'rounded-xl',
    shape: 'HEX'
  }
];

export function getAppIconPreset(key: string): AppIconPreset {
  return APP_ICON_PRESETS.find((p) => p.key === key) ?? APP_ICON_PRESETS[0];
}

export function buildIconSvgMarkup(preset: AppIconPreset): string {
  const gradId = `g_${preset.key}`;
  let inner = '';
  switch (preset.shape) {
    case 'CALENDAR':
      inner = `<rect x="16" y="18" width="32" height="28" rx="6" fill="none" stroke="${preset.fgColor}" stroke-width="4.5"/><line x1="16" y1="28" x2="48" y2="28" stroke="${preset.fgColor}" stroke-width="4"/><path d="M25 36 l5 5 9-9" fill="none" stroke="${preset.fgColor}" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round"/>`;
      break;
    case 'CROWN':
      inner = `<path d="M16 42 L18 24 L27 32 L32 20 L37 32 L46 24 L48 42 Z" fill="none" stroke="${preset.fgColor}" stroke-width="4" stroke-linejoin="round"/><rect x="18" y="45" width="28" height="4" rx="2" fill="${preset.fgColor}"/>`;
      break;
    case 'SHIELD':
      inner = `<path d="M32 14 L48 20 V33 C48 42 40 48 32 51 C24 48 16 42 16 33 V20 Z" fill="none" stroke="${preset.fgColor}" stroke-width="4.2" stroke-linejoin="round"/><path d="M25 33 l5 5 10-10" fill="none" stroke="${preset.fgColor}" stroke-width="4.2" stroke-linecap="round" stroke-linejoin="round"/>`;
      break;
    case 'RING':
      inner = `<circle cx="32" cy="32" r="16" fill="none" stroke="${preset.fgColor}" stroke-width="4.5"/><path d="M32 21 v11 l7 4" fill="none" stroke="${preset.fgColor}" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round"/>`;
      break;
    case 'HEX':
      inner = `<polygon points="32,14 48,23 48,41 32,50 16,41 16,23" fill="none" stroke="${preset.fgColor}" stroke-width="4.2" stroke-linejoin="round"/><path d="M25 32 l5 5 9-9" fill="none" stroke="${preset.fgColor}" stroke-width="4.2" stroke-linecap="round" stroke-linejoin="round"/>`;
      break;
    default:
      inner = `<rect x="15" y="15" width="34" height="34" rx="10" fill="none" stroke="${preset.fgColor}" stroke-width="4"/><path d="M24 33 l6 6 11-12" fill="none" stroke="${preset.fgColor}" stroke-width="4.8" stroke-linecap="round" stroke-linejoin="round"/>`;
      break;
  }
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><defs><linearGradient id="${gradId}" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${preset.bgStart}"/><stop offset="100%" stop-color="${preset.bgEnd}"/></linearGradient></defs><rect width="64" height="64" rx="${preset.shape === 'RING' ? '32' : '16'}" fill="url(#${gradId})"/>${inner}</svg>`;
}

export function applyAppIconToDom(iconKey: AppIconKey) {
  const preset = getAppIconPreset(iconKey);
  const svg = buildIconSvgMarkup(preset);
  const dataUrl = `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`;
  let link = document.querySelector<HTMLLinkElement>("link[rel='icon']");
  if (!link) {
    link = document.createElement('link');
    link.rel = 'icon';
    document.head.appendChild(link);
  }
  link.type = 'image/svg+xml';
  link.href = dataUrl;
}

export function getThemePreset(key: string): AppThemePreset {
  return THEME_PRESETS.find((p) => p.key === key) ?? THEME_PRESETS[0];
}

export function applyThemeToDom(presetKey: ThemePresetKey, isDark: boolean) {
  const preset = getThemePreset(presetKey);
  const tokens = isDark ? preset.dark : preset.light;
  const root = document.documentElement;
  root.classList.toggle('dark', isDark);
  root.style.setProperty('--color-primary', tokens.primary);
  root.style.setProperty('--color-on-primary', tokens.onPrimary);
  root.style.setProperty('--color-secondary', tokens.secondary);
  root.style.setProperty('--color-on-secondary', tokens.onSecondary);
  root.style.setProperty('--color-tertiary', tokens.tertiary);
  root.style.setProperty('--color-bg', tokens.bg);
  root.style.setProperty('--color-surface', tokens.surface);
  root.style.setProperty('--color-surface-variant', tokens.surfaceVariant);
  root.style.setProperty('--color-border', tokens.border);
  root.style.setProperty('--color-text-main', tokens.textMain);
  root.style.setProperty('--color-text-muted', tokens.textMuted);
  root.style.setProperty('--hero-gradient', preset.heroGradient);
}
