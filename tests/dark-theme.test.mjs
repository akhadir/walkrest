import fs from 'fs';
import assert from 'assert';

const html = fs.readFileSync(new URL('../index.html', import.meta.url), 'utf8');
const sw = fs.readFileSync(new URL('../sw.js', import.meta.url), 'utf8');

// OS/browser dark-mode signals
assert.match(html, /<meta\s+name="color-scheme"\s+content="light dark"\s*\/?>/i, 'missing color-scheme meta');
assert.match(html, /prefers-color-scheme:\s*dark/i, 'missing prefers-color-scheme dark support');
assert.match(html, /<meta\s+name="theme-color"[^>]*media="\(prefers-color-scheme:\s*dark\)"[^>]*>/i, 'missing dark theme-color meta');
assert.match(html, /matchMedia\('\(prefers-color-scheme: dark\)'\)/, 'missing JS OS theme detection');

// Browser parameter override (?theme=dark|light|auto)
assert.match(html, /URLSearchParams\(location\.search\)\.get\('theme'\)/, 'missing ?theme parameter support');
assert.match(html, /data-theme['"]?,\s*theme/, 'missing data-theme attribute setting');
assert.match(html, /:root\[data-theme="dark"\]/, 'missing explicit dark theme styles');
assert.match(html, /:root\[data-theme="light"\]/, 'missing explicit light theme styles');

// Both palettes define the key variables
const darkBlock = html.split(':root[data-theme="dark"]')[1].split('}')[0];
for (const name of ['--bg', '--card', '--text', '--muted', '--border', '--accent', '--surface-soft']) {
  assert.match(darkBlock, new RegExp(name.replace(/-/g, '\\-') + '\\s*:'), `dark palette missing ${name}`);
  assert.match(html.split('<style>')[1].split('</style>')[0].split(':root[data-theme="dark"]')[0],
    new RegExp(name.replace(/-/g, '\\-') + '\\s*:'), `light palette missing ${name}`);
}

// Key surfaces use theme variables rather than hardcoded light colors
assert.ok(!/\.card\s*\{[^}]*background:\s*#fff/i.test(html), 'card should use var(--card)');
assert.ok(!/body\s*\{[^}]*background:\s*#f6f7fb/i.test(html), 'body should use var(--bg)');
assert.ok(!/background:\s*#ecfdf5/i.test(html), 'hardcoded light walk color remains');
assert.ok(!/background:\s*#ffffff/i.test(html), 'hardcoded white surface remains');

// Service worker cache bumped so updated styles are picked up
assert.match(sw, /walk-rest-timer-v4/, 'sw cache should be bumped');

console.log('ok');
