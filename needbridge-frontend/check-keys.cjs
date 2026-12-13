const fs = require('fs');

const en = JSON.parse(fs.readFileSync('src/i18n/locales/en/translation.json', 'utf8'));
const ta = JSON.parse(fs.readFileSync('src/i18n/locales/ta/translation.json', 'utf8'));
const hi = JSON.parse(fs.readFileSync('src/i18n/locales/hi/translation.json', 'utf8'));

function leafKeys(obj, prefix, out) {
  if (!out) out = new Set();
  for (const k in obj) {
    const path = prefix ? prefix + '.' + k : k;
    if (typeof obj[k] === 'object' && obj[k] !== null && !Array.isArray(obj[k])) {
      leafKeys(obj[k], path, out);
    } else {
      out.add(path);
    }
  }
  return out;
}

function emptyStringKeys(obj, prefix, out) {
  if (!out) out = new Set();
  for (const k in obj) {
    const path = prefix ? prefix + '.' + k : k;
    if (typeof obj[k] === 'object' && obj[k] !== null && !Array.isArray(obj[k])) {
      emptyStringKeys(obj[k], path, out);
    } else if (typeof obj[k] === 'string' && obj[k].trim() === '') {
      out.add(path);
    }
  }
  return out;
}

const enKeys = leafKeys(en);
const taKeys = leafKeys(ta);
const hiKeys = leafKeys(hi);

console.log('en keys:', enKeys.size);
console.log('ta keys:', taKeys.size, '| missing in ta:', enKeys.size - taKeys.size);
console.log('hi keys:', hiKeys.size, '| missing in hi:', enKeys.size - hiKeys.size);

const missingInTa = [];
for (const k of enKeys) { if (!taKeys.has(k)) missingInTa.push(k); }
const missingInHi = [];
for (const k of enKeys) { if (!hiKeys.has(k)) missingInHi.push(k); }

console.log('\n--- missing in ta (' + missingInTa.length + ') ---');
missingInTa.forEach(k => console.log(k));

console.log('\n--- missing in hi (' + missingInHi.length + ') ---');
missingInHi.forEach(k => console.log(k));

const emptyTa = emptyStringKeys(ta);
const emptyHi = emptyStringKeys(hi);

console.log('\n--- ta empty string keys (' + emptyTa.size + ') ---');
emptyTa.forEach(k => console.log(k));

console.log('\n--- hi empty string keys (' + emptyHi.size + ') ---');
emptyHi.forEach(k => console.log(k));
