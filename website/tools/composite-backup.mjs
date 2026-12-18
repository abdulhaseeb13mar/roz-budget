#!/usr/bin/env node
// Builds backup-dark.png (Google Drive connected) for the website. The emulator has no Google account,
// so the live screen can only show "Off"; this takes the Roborazzi golden of the connected state (no
// system bars) and puts it under the status bar and gesture handle of the live emulator screenshot
// (backup-off-dark.png), lined up on the screen title.
// Usage: node tools/composite-backup.mjs <golden.png> <backup-off-dark.png> <out.png>
import sharp from 'sharp';

const W = 1080;
const H = 2400;
const [goldenPath, emuPath, out] = process.argv.slice(2);
if (!goldenPath || !emuPath || !out) {
  console.error('Usage: node tools/composite-backup.mjs <golden.png> <backup-off-dark.png> <out.png>');
  process.exit(2);
}

// First row with light text pixels in the title area (right of the back arrow).
async function firstTextRow(buf, yStart) {
  const { data, info } = await sharp(buf).raw().toBuffer({ resolveWithObject: true });
  for (let y = yStart; y < info.height; y++) {
    for (let x = 140; x < 600; x++) {
      const i = (y * info.width + x) * info.channels;
      if (data[i] > 180 && data[i + 1] > 180 && data[i + 2] > 180) return y;
    }
  }
  throw new Error('No title text found');
}

const golden = await sharp(goldenPath).resize({ width: W, kernel: 'lanczos3' }).png().toBuffer();
const goldenHeight = (await sharp(golden).metadata()).height;
const emu = await sharp(emuPath).png().toBuffer();
const offset = (await firstTextRow(emu, 150)) - (await firstTextRow(golden, 0));
if (offset < 60 || offset > 220) throw new Error(`Unexpected status bar offset ${offset}`);

const statusBar = await sharp(emu).extract({ left: 0, top: 0, width: W, height: offset }).toBuffer();
const handle = await sharp(emu).extract({ left: 360, top: 2346, width: 360, height: 44 }).toBuffer();
const body = await sharp(golden)
  .extract({ left: 0, top: 0, width: W, height: Math.min(goldenHeight, H - offset) })
  .toBuffer();
await sharp({ create: { width: W, height: H, channels: 3, background: '#0B0F0C' } })
  .composite([
    { input: body, left: 0, top: offset },
    { input: statusBar, left: 0, top: 0 },
    { input: handle, left: 360, top: 2346 },
  ])
  .png()
  .toFile(out);
console.log(`backup-dark.png composed (status bar ${offset} px)`);
