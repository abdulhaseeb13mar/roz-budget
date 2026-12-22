import {continueRender, delayRender, staticFile} from 'remotion';
import robotoUrl from '@fontsource-variable/roboto/files/roboto-latin-wght-normal.woff2';

/** Midnight Lime, straight from the app's Palette.kt (dark theme). */
export const C = {
  bg: '#0B0F0C',
  bg2: '#080B09',
  surface: '#111614',
  surfaceAlt: '#171C19',
  surfaceHigh: '#1D2420',
  surfaceHighest: '#232B26',
  border: '#26302A',
  text: '#F3F4F6',
  text2: '#D1D5DB',
  muted: '#9CA3AF',
  lime: '#B9F34A',
  lime2: '#A3E635',
  limePale: '#E4FF9C',
  limeSoft: '#2A3A12',
  onLime: '#0B0F0C',
  error: '#F87171',
  success: '#4ADE80',
  info: '#60A5FA',
  warning: '#FBBF24',
  orange: '#FB923C',
  sky: '#38BDF8',
  amber: '#FBBF24',
  violet: '#A78BFA',
  green: '#4ADE80',
  cyan: '#22D3EE',
  red: '#F87171',
  rose: '#FB7185',
} as const;

export const F = {
  display: 'Unbounded',
  mono: 'JetBrains Mono',
  app: 'Roboto Variable',
} as const;

export const W = 1080;
export const H = 1920;
export const FPS = 60;

/**
 * Where text and calls to action may go: clear of the caption, buttons and profile row that TikTok,
 * Reels and Shorts draw over a 1080×1920 video.
 */
export const SAFE = {top: 220, bottom: 1500, left: 72, right: 960} as const;

const faces: [string, string, string][] = [
  [F.display, staticFile('fonts/unbounded.woff2'), '200 900'],
  [F.mono, staticFile('fonts/jetbrains-mono.woff2'), '100 800'],
  [F.app, robotoUrl, '100 900'],
];

let loading: Promise<void> | null = null;

/** Loads the three typefaces once and holds the render until they are ready. */
export const loadFonts = () => {
  if (loading || typeof document === 'undefined') return loading;
  const handle = delayRender('Loading fonts');
  loading = Promise.all(
    faces.map(async ([family, url, weight]) => {
      const face = new FontFace(family, `url(${url}) format('woff2')`, {weight});
      await face.load();
      document.fonts.add(face);
    }),
  ).then(() => continueRender(handle));
  return loading;
};
