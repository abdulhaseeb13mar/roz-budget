// Renders chosen frames of a composition for review: node scripts/stills.mjs <comp> <outDir> <scale> f1 f2 …
import {bundle} from '@remotion/bundler';
import {openBrowser, renderStill, selectComposition} from '@remotion/renderer';
import {mkdirSync} from 'node:fs';
import path from 'node:path';

const [comp, dir, scale, ...frames] = process.argv.slice(2);
mkdirSync(dir, {recursive: true});
const serveUrl = await bundle({entryPoint: path.resolve('src/index.ts'), publicDir: path.resolve('public')});
const chromiumOptions = {gl: 'angle-egl'};
const browser = await openBrowser('chrome', {chromiumOptions});
const composition = await selectComposition({serveUrl, id: comp, chromiumOptions, puppeteerInstance: browser});
for (const f of frames.map(Number)) {
  await renderStill({
    composition, serveUrl, frame: f, scale: Number(scale), imageFormat: 'jpeg', jpegQuality: 92, chromiumOptions, puppeteerInstance: browser,
    output: path.join(dir, `${String(f).padStart(4, '0')}.jpg`),
    onBrowserLog: (l) => l.type === 'error' && console.log('browser:', l.text),
  });
}
await browser.close({silent: true});
process.exit(0);
