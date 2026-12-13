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
  ['JS contains HeroAnimation CSS classes', () => js.includes('hero-anim')],
  ['JS contains hero-stage', () => js.includes('hero-stage')],
  ['JS contains hero-request', () => js.includes('hero-request')],
  ['JS contains hero-provider', () => js.includes('hero-provider')],
  ['JS contains hero-unfulfilled', () => js.includes('hero-unfulfilled')],
  ['JS contains stageLabel', () => js.includes('stageLabel')],
  ['JS contains hero.stageLabel', () => js.includes('hero.stageLabel')],
  ['JS contains i18next', () => js.includes('i18next')],
];

let ok = true;
for (const [label, fn] of checks) {
  const pass = fn();
  console.log(pass ? '✓' : '✗', label);
  if (!pass) ok = false;
}

console.log('\nJS size:', js.length, 'bytes');
console.log('CSS size:', css.length, 'bytes');
console.log('overall:', ok ? 'all checks passed' : 'some checks failed');
