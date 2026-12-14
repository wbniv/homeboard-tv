'use strict';
// Structural fallback when the browser image is unavailable; this is not a visual test.
const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const html = fs.readFileSync('docs/plans/2026-12-14-multi-screen-broadcast/index.html', 'utf8');
const script = html.match(/<script>([\s\S]*?)<\/script>/)[1];
const box = {innerHTML: '', querySelectorAll: () => []};
const controls = {insertAdjacentHTML: (_where, text) => { controls.added = text; }};
const handlers = {};
const document = {getElementById: () => box, querySelector: () => controls, querySelectorAll: () => [],
  addEventListener: (type, handler) => { handlers[type] = handler; }};
const context = vm.createContext({document});
vm.runInContext(script, context);
for (const state of ['choose', 'pair', 'checking', 'identity', 'pairedchoose', 'pairedplaying', 'busy', 'approval', 'seekfail']) {
  vm.runInContext(`show(${JSON.stringify(state)})`, context);
  assert.ok(box.innerHTML.includes('class="title"'), state);
}
assert.match(controls.added, /data-state="pair"/);
assert.doesNotMatch(html, /Video and audio are not re-encoded/);
assert.ok(handlers.click);
console.log('Broadcast mockup includes approval and identity states');
