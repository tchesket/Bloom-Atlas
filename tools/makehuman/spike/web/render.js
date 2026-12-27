// usage: node render.js cfg.json  (cfg.views[i].out = output png path)
const { chromium } = require('playwright'); const fs = require('fs');
(async () => {
  const cfg = JSON.parse(fs.readFileSync(process.argv[2]));
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage(); p.on('console', m => { if (m.type() === 'error') console.log('PAGE', m.text()); });
  await p.goto('http://127.0.0.1:8766/web/render.html'); await p.waitForFunction('window.ready === true');
  const outs = await p.evaluate(c => window.run(c), cfg);
  outs.forEach((d, i) => fs.writeFileSync(cfg.views[i].out, Buffer.from(d.split(',')[1], 'base64')));
  await b.close(); console.log('rendered', outs.length);
})();
// AI Studio sync refresh 2026-12-22
