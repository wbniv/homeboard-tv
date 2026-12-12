/* Pure model and translation contracts; run inside the browser/build container. */
const fs=require('fs'),vm=require('vm'),assert=require('assert');
const scope={window:{}};vm.createContext(scope);for(const file of ['model.js','strings.js','clock.js','grocery.js'])vm.runInContext(fs.readFileSync('launcher/app/src/main/assets/phone/'+file,'utf8'),scope);
scope.window.PhoneClock.configureDefaults(require('./phone-fixture.cjs').worldClockDefaults);
const M=scope.window.PhoneModel,copy=v=>JSON.parse(JSON.stringify(v));
const draft={headerClock:copy(require('./world-clock-default-fixture.json').settings),columns:8,rows:4,artwork:'small',favorites:['a','b','c'],widgets:[]};
M.add(draft,'rain');M.add(draft,'calendar');M.add(draft,'air');M.add(draft,'favorites');
assert.equal(M.validate(draft),null);assert.deepEqual(copy(M.move(draft.favorites,0,2)),['b','c','a']);assert.deepEqual(draft.favorites,['a','b','c']);
const scaled=copy(draft);scaled.columns=16;scaled.rows=8;scaled.widgets=scaled.widgets.slice(0,1);scaled.widgets[0].width=16;
assert.equal(M.validate(scaled),null);
scaled.columns=25;assert.equal(M.validate(scaled).kind,'grid');
const local=copy(draft);local.widgets[0].settings.hours=48;
// Live changes: a draft difference as path operations and the same operations applied again.
const ops=M.opsBetween(draft,local);assert.deepEqual(ops,[{op:'set',path:['widgets',draft.widgets[0].key,'settings','hours'],value:48}]);
assert(M.same(M.applyOps(draft,ops),local),'applying the operations reproduces the edit');assert.equal(draft.widgets[0].settings.hours,24,'applyOps works on a copy');
const inPlace=copy(draft),held=inPlace.widgets[0].settings;M.applyOps(inPlace,ops,true);assert.equal(held.hours,48,'in place keeps the objects forms hold');
const added=copy(draft);const key=M.add(added,'rain').key;const addOps=M.opsBetween(draft,added);assert.equal(addOps.length,1);assert.deepEqual(addOps[0].path,['widgets',key]);assert(M.same(M.applyOps(draft,addOps),added));
const dropped=copy(draft);dropped.widgets.shift();assert.deepEqual(M.opsBetween(draft,dropped).map(o=>o.op),['remove']);
assert.deepEqual(M.opsBetween(draft,M.applyOps(draft,[{op:'remove',path:['widgets','widget:nothing']}])),[],'removing what is not there changes nothing');
const lists=copy(draft);lists.groceries={groceries:{id:'groceries',items:[{id:'a',name:'Milk',note:''},{id:'b',name:'Eggs',note:''}],products:[]}};
const edited=copy(lists);edited.groceries.groceries.items[0].note='oat';edited.groceries.groceries.items.push({id:'c',name:'Limes',note:''});
const itemOps=M.opsBetween(lists,edited);assert.deepEqual(itemOps.map(o=>o.path.join('/')),['groceries/groceries/items/a/note','groceries/groceries/items/c'],'list records are addressed by id');assert(M.same(M.applyOps(lists,itemOps),edited));
const reordered=copy(lists);reordered.groceries.groceries.items.reverse();assert.deepEqual(M.opsBetween(lists,reordered).map(o=>o.path.join('/')),['groceries/groceries/items'],'a reorder is one whole-list change');
const both=M.applyOps(M.applyOps(lists,[{op:'set',path:['groceries','groceries','items','a','note'],value:'oat'}]),[{op:'set',path:['groceries','groceries','items','b','note'],value:'free range'}]);assert.equal(both.groceries.groceries.items[0].note,'oat');assert.equal(both.groceries.groceries.items[1].note,'free range');
const fixed=copy(draft);fixed.widgets[0].settings={...fixed.widgets[0].settings,locationSource:'fixed',latitude:100,longitude:10};assert.equal(M.validate(fixed).kind,'coordinates');
const overlap=copy(draft);overlap.widgets[1].column=0;overlap.widgets[1].row=0;assert.equal(M.validate(overlap).kind,'placement');assert.equal(M.validPosition(draft,{...draft.widgets[0],column:-1}),false);
const extra=copy(draft);M.add(extra,'rain');const recommended=M.recommended(extra);assert.equal(recommended.widgets.length,5);assert.equal(recommended.widgets[4].page,1);assert.equal(M.validate(recommended),null);assert.deepEqual(copy(recommended.favorites),draft.favorites);
assert.equal(M.diff(draft,local).length,1);assert.equal(M.diff(draft,local)[0].group,'hours');
assert.deepEqual(Object.keys(scope.window.PhoneStrings.en).sort(),Object.keys(scope.window.PhoneStrings.th).sort());
for(const key of Object.keys(scope.window.PhoneStrings.en)){const placeholders=s=>(s.match(/\{\w+\}/g)||[]).sort();assert.deepEqual(placeholders(scope.window.PhoneStrings.en[key]),placeholders(scope.window.PhoneStrings.th[key]),key);}
const clockDraft=copy(draft);M.add(clockDraft,'world_clock');assert.equal(M.validate(clockDraft),null);
console.log('Phone model: draft isolation, collision/range validation, live path operations (by widget key and list-record id), recommended extras, semantic labels, EN/TH parity passed');
