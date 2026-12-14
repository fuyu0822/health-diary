// 外观：六套配色、深浅两套、四档字号。和安卓版一一对应。

export const SCHEMES = [
  { id: 'lime', name: '青柠', accent: '#B9E26B', bg: '#CBE39A', bgDark: '#161C0E' },
  { id: 'sky', name: '海盐蓝', accent: '#8EC5F5', bg: '#C9DFF6', bgDark: '#0E1620' },
  { id: 'peach', name: '蜜桃', accent: '#FFB59E', bg: '#FAD6CC', bgDark: '#20140F' },
  { id: 'oat', name: '燕麦', accent: '#E3C489', bg: '#E6DCC8', bgDark: '#1B1811' },
  { id: 'mint', name: '薄荷', accent: '#7ED9B8', bg: '#C3EADB', bgDark: '#0C1A15' },
  { id: 'lilac', name: '丁香', accent: '#B4A4F0', bg: '#D9D1F4', bgDark: '#15121F' },
];

export const FONT_SCALES = [1, 1.15, 1.3, 1.45];
export const FONT_NAMES = ['标准', '大', '特大', '超大'];

export function applyTheme(theme) {
  const root = document.documentElement;
  root.dataset.scheme = theme.scheme;
  root.dataset.mode = theme.mode;
  root.style.setProperty('--font-scale', FONT_SCALES[theme.font] || 1.15);

  const s = SCHEMES.find((x) => x.id === theme.scheme) || SCHEMES[0];
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.content = theme.mode === 'dark' ? s.bgDark : s.bg;
}

/** 画布上取当前主题的颜色。 */
export function cssVar(name) {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}
