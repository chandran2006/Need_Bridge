import { readFileSync, readdirSync } from 'fs';

const out = readFileSync('dist/index.html', 'utf8');
const [cssFile, jsFile] = readdirSync('dist/assets')
  .filter(f => f.endsWith('.css') || f.endsWith('.js'))
  .map(f => `dist/assets/${f}`);
const css = readFileSync(cssFile, 'utf8');
const js = readFileSync(jsFile, 'utf8');

const checks = [
  ['index.html lang attr', () => out.includes('lang=')],
  ['index.html NeedBridge title', () => out.includes('NeedBridge')],
  ['CSS dark theme overrides', () => css.includes('.dark')],
  ['JS contains HeroAnimation', () => js.includes('HeroAnimation')],
  ['JS contains i18next', () => js.includes('i18next')],
  ['JS contains useTranslation', () => js.includes('useTranslation')],
  ['JS contains LanguageSelector', () => js.includes('LanguageSelector')],
  ['JS contains ThemeToggle', () => js.includes('ThemeToggle')],
  ['JS contains PublicLayout', () => js.includes('PublicLayout')],
];

let ok = true;
for (const [label, fn] of checks) {
  const pass = fn();
  console.log(`${pass ? '✓' : '✗'} ${label}`);
  if (!pass) ok = false;
}

console.log('\nindex.html size:', out.length, 'bytes');
console.log('CSS size:', css.length, 'bytes');
console.log('JS size:', js.length, 'bytes');
console.log('\noverall:', ok ? 'all checks passed' : 'some checks failed');
