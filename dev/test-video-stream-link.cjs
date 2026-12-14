'use strict';
// Exercise the real phone video renderer without a browser or Android device.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
class Element {
  constructor(tag, text = '', className = '') { this.tag = tag; this.textContent = text; this.className = className; this.dataset = {}; this.children = []; }
  append(...children) { this.children.push(...children); }
  replaceChildren(...children) { this.children = children; }
  setAttribute() { }
  addEventListener() { }
}
const window = {};
const context = {window, navigator: {userAgent: 'Android'}, location: {origin: 'http://192.168.1.8:8080'},
  setTimeout, clearTimeout, encodeURIComponent};
vm.runInNewContext(fs.readFileSync('launcher/app/src/main/assets/phone/videos.js', 'utf8'), context);
const parent = new Element('main'), disposers = [];
const el = (tag, text, cls) => new Element(tag, text, cls);
window.PhoneVideos.render(parent, {
  state: {tvId: 'stable-tv-id', tv: 'Kitchen & TV', appId: 'net.biohack.homeboard.debug'}, el,
  button: (label, action) => Object.assign(el('button', label), {action}), note: () => {},
  field: () => el('input'), t: key => key, api: async () => ({}), announce: () => {},
  session: () => 'session-secret', disposers,
});
const card = parent.children.find(child => child.className === 'video-stream');
assert.ok(card);
assert.equal(card.dataset.link,
  'intent://stream?tv=http%3A%2F%2F192.168.1.8%3A8080&token=session-secret&name=Kitchen%20%26%20TV&tvId=stable-tv-id#Intent;scheme=homeboard;package=net.biohack.homeboard.debug;end');
disposers.forEach(dispose => dispose());
console.log('Phone stream link carries the selected TV identity');
