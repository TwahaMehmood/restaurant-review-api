// Syntax-checks every script in the generated collection and validates JSON bodies.
const fs = require('fs');
const path = require('path');
const c = JSON.parse(fs.readFileSync(path.join(__dirname, '..', 'Restaurant Review API.postman_collection.json'), 'utf8'));
let scripts = 0, bodies = 0, errors = 0;
function checkScript(owner, ev) {
  const src = ev.script.exec.join('\n');
  scripts++;
  try { new Function('pm', 'CryptoJS', 'return (async function(){' + src + '\n})'); }
  catch (e) { errors++; console.log('SCRIPT ERROR in', owner, ev.listen, '-', e.message); }
}
(function walk(items, prefix) {
  items.forEach((i) => {
    const name = prefix + ' > ' + i.name;
    if (i.item) return walk(i.item, name);
    (i.event || []).forEach((ev) => checkScript(name, ev));
    const b = i.request.body;
    if (b && b.options && b.options.raw.language === 'json') {
      bodies++;
      const raw = b.raw.replace(/\{\{[^}]+\}\}/g, 'x');
      try { JSON.parse(raw); } catch (e) {
        if (!/Malformed/i.test(i.name)) { errors++; console.log('BODY ERROR in', name, '-', e.message); }
      }
    }
  });
})(c.item, '');
(c.event || []).forEach((ev) => checkScript('collection', ev));
console.log('scripts:', scripts, 'json bodies:', bodies, 'errors:', errors);
process.exit(errors ? 1 : 0);
