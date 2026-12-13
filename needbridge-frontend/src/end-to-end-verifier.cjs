const { readFileSync, readdirSync } = require('node:fs');

const out = readFileSync('dist/index.html', 'utf8');
const [cssFile] = readdirSync('dist/assets')
  .filter(f => f.endsWith('.css'))
  .map(f => `dist/assets/${f}`);
const css = readFileSync(cssFile, 'utf8');

const checks = [
  ['index.html has lang attribute', () => out.includes('lang=')],
  ['index.html has NeedBridge title', () => out.includes('NeedBridge')],
  ['CSS has dark theme overrides', () => css.includes('.dark')],
];

let ok = true;
for (const [label, fn] of checks) {
  const pass = fn();
  console.log(`${pass ? '✓' : '✗'} ${label}`);
  if (!pass) ok = false;
}

console.log('\noverall:', ok ? 'all checks passed' : 'some checks failed');
process.exit(ok ? 0 : 1);
