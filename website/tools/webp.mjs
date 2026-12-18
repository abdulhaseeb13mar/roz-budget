#!/usr/bin/env node
// Converts app screenshots (PNG, 1080x2400 from the emulator) to WebP for the website.
// Usage: node tools/webp.mjs <in-dir> <out-dir> [width=720] [quality=82] [names...]
// With names, only <name>.png files are converted; otherwise every PNG in <in-dir>.
import { mkdir, readdir } from 'node:fs/promises';
import path from 'node:path';
import sharp from 'sharp';

const [inDir, outDir, width = '720', quality = '82', ...names] = process.argv.slice(2);
if (!inDir || !outDir) {
  console.error('Usage: node tools/webp.mjs <in-dir> <out-dir> [width] [quality] [names...]');
  process.exit(2);
}
await mkdir(outDir, { recursive: true });
const files = names.length
  ? names.map((n) => `${n}.png`)
  : (await readdir(inDir)).filter((f) => f.endsWith('.png')).sort();
for (const file of files) {
  const out = path.join(outDir, file.replace(/\.png$/, '.webp'));
  const info = await sharp(path.join(inDir, file))
    .resize({ width: Number(width), kernel: 'lanczos3' })
    .webp({ quality: Number(quality), effort: 6, smartSubsample: true })
    .toFile(out);
  console.log(`${path.basename(out)}  ${info.width}x${info.height}  ${(info.size / 1024).toFixed(0)} KB`);
}
