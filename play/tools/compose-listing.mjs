// Composes the Play listing images from raw emulator screenshots (made-up data only, never a phone):
// 8 captioned phone screenshots (1080x1920) and the feature graphic (1024x500), as 24-bit PNGs.
//
//   node play/tools/compose-listing.mjs <raw-dir> [out-dir]     # out-dir: play/listing/en-US/images
//
// <raw-dir> holds the PNGs written by website/tools/capture_screens.py (RAW_DIR=... SEED_CURRENCY=USD),
// plus backup-dark.png from capture-screens.sh. Pages are drawn by headless Chrome with the website's
// Unbounded font, then flattened with sharp (website/node_modules), since Play wants no alpha.
import { execFileSync } from "node:child_process";
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync, copyFileSync, existsSync } from "node:fs";
import { createRequire } from "node:module";
import { tmpdir } from "node:os";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const sharp = createRequire(join(root, "website/package.json"))("sharp");
const CHROME = process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";

const [rawDir, outArg] = process.argv.slice(2);
if (!rawDir) {
  console.error("usage: node play/tools/compose-listing.mjs <raw-dir> [out-dir]");
  process.exit(2);
}
const outDir = resolve(outArg ?? join(root, "play/listing/en-US/images"));

// Order is the store's order: the first three are what most people see.
const SHOTS = [
  ["add-dark", "Log an expense in seconds", "Suggestions that know the time, and sums like 18.50 + 6 done for you"],
  ["home-dark", "Your month at a glance", "The month's total, where it went, and every expense by day"],
  ["insights-overview-light", "Insights in plain words", "This month against last month and your usual"],
  ["insights-pace-dark", "See where the month is heading", "Your running total against last month and your average"],
  ["explore-totals-dark", "Totals for any period", "Days, weeks, weekends, months, quarters or years"],
  ["insights-categories-dark", "Know where it goes", "Every category's share and how it is changing"],
  ["compare-dark", "Compare any two periods", "Fairly, day for day, even while a month is running"],
  ["backup-dark", "Backed up to your own Drive", "Automatic, from three times a day to once a year"],
];

const dataUrl = (file, type) => `data:${type};base64,${readFileSync(file).toString("base64")}`;
const font = dataUrl(join(root, "website/public/assets/fonts/unbounded.woff2"), "font/woff2");
const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;");

const css = `
@font-face { font-family: Unbounded; src: url(${font}) format("woff2"); font-weight: 200 900; }
* { margin: 0; box-sizing: border-box; }
html, body { width: 100%; height: 100%; overflow: hidden; background: #0B0F0C; color: #F3F4F6; }
body { font-family: Roboto, "Helvetica Neue", Arial, sans-serif; position: relative; }
.glow { position: absolute; inset: 0; background: radial-gradient(70% 45% at 50% 0%, rgba(185,243,74,.22), rgba(185,243,74,0) 70%); }
`;

function shotPage(img, title, sub) {
  return `<!doctype html><html><head><meta charset="utf-8"><style>${css}
.cap { position: absolute; left: 80px; right: 80px; top: 96px; text-align: center; }
h1 { font-family: Unbounded; font-weight: 700; font-size: 66px; line-height: 1.08; letter-spacing: -1.5px; }
p { margin-top: 26px; font-size: 36px; line-height: 1.3; color: #C9CED6; }
.phone { position: absolute; left: 50%; top: 470px; width: 820px; transform: translateX(-50%);
  border-radius: 56px 56px 0 0; border: 10px solid #1D2420; border-bottom: 0; overflow: hidden;
  box-shadow: 0 30px 90px rgba(0,0,0,.55), 0 0 0 2px #2F3A33; }
.phone img { display: block; width: 100%; }
</style></head><body><div class="glow"></div>
<div class="cap"><h1>${esc(title)}</h1><p>${esc(sub)}</p></div>
<div class="phone"><img src="${img}"></div></body></html>`;
}

function featurePage(logo, img) {
  return `<!doctype html><html><head><meta charset="utf-8"><style>${css}
.glow { background: radial-gradient(60% 90% at 80% 10%, rgba(185,243,74,.25), rgba(185,243,74,0) 70%); }
.brand { position: absolute; left: 72px; top: 118px; width: 560px; }
.row { display: flex; align-items: center; gap: 26px; }
.row img { width: 104px; height: 104px; border-radius: 26px; }
h1 { font-family: Unbounded; font-weight: 700; font-size: 56px; letter-spacing: -1.5px; }
p { margin-top: 34px; font-family: Unbounded; font-weight: 500; font-size: 30px; line-height: 1.3; color: #E4FF9C; }
small { display: block; margin-top: 22px; font-size: 22px; color: #9CA3AF; letter-spacing: .3px; }
.phone { position: absolute; right: 70px; top: 48px; width: 290px; border-radius: 34px 34px 0 0;
  border: 6px solid #1D2420; border-bottom: 0; overflow: hidden; box-shadow: 0 20px 60px rgba(0,0,0,.6), 0 0 0 2px #2F3A33; }
.phone img { display: block; width: 100%; }
</style></head><body><div class="glow"></div>
<div class="brand"><div class="row"><img src="${logo}"><h1>Roz Budget</h1></div>
<p>Log it in seconds.<br>Understand it for years.</p><small>No account · No ads · Works offline</small></div>
<div class="phone"><img src="${img}"></div></body></html>`;
}

function render(html, width, height, out, work) {
  const page = join(work, "page.html");
  const png = join(work, "page.png");
  writeFileSync(page, html);
  rmSync(png, { force: true });
  execFileSync(CHROME, [
    "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
    "--run-all-compositor-stages-before-draw", "--virtual-time-budget=4000",
    `--window-size=${width},${height}`, `--screenshot=${png}`, `file://${page}`,
  ], { stdio: "ignore" });
  return sharp(png).resize(width, height, { fit: "cover", position: "top" }).flatten({ background: "#0B0F0C" })
    .removeAlpha().png({ compressionLevel: 9 }).toFile(out);
}

const work = mkdtempSync(join(tmpdir(), "rozbudget-listing-"));
try {
  const shotsDir = join(outDir, "phoneScreenshots");
  mkdirSync(shotsDir, { recursive: true });
  for (const [i, [name, title, sub]] of SHOTS.entries()) {
    const file = join(rawDir, `${name}.png`);
    if (!existsSync(file)) throw new Error(`missing ${file}`);
    await render(shotPage(dataUrl(file, "image/png"), title, sub), 1080, 1920, join(shotsDir, `${i + 1}_${name}.png`), work);
    console.log(`phoneScreenshots/${i + 1}_${name}.png`);
  }
  await render(featurePage(dataUrl(join(root, "website/brand/logo-1024.png"), "image/png"), dataUrl(join(rawDir, "home-dark.png"), "image/png")),
    1024, 500, join(outDir, "featureGraphic.png"), work);
  console.log("featureGraphic.png");
  copyFileSync(join(root, "AppIcons/playstore.png"), join(outDir, "icon.png"));
  console.log("icon.png");
} finally {
  rmSync(work, { recursive: true, force: true });
}
