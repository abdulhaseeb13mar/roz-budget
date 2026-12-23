// Renders the finished videos into marketing/videos/.
//   node scripts/render.mjs [film …] [--cta soon|live|both] [--frames a-b[,c-d …]] [--draw-only | --encode-only | --covers-only] [--draft]
// Pictures are drawn at twice the size and scaled down, so every edge is clean. Both end cards share all frames up to the
// call to action. --frames redraws those stretches and reuses the rest; --draw-only leaves the encoding for later;
// --covers-only writes just the cover pictures, subtitles and captions; --draft is a quick half-size look.
import {bundle} from '@remotion/bundler';
import {renderFrames, selectComposition} from '@remotion/renderer';
import {execFileSync} from 'node:child_process';
import {existsSync, linkSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync} from 'node:fs';
import path from 'node:path';
import {load} from './lib.mjs';

const FILMS = {
  leak: {file: 'roz-budget-the-leak', title: 'The Leak'},
  plans: {file: 'roz-budget-our-plans', title: 'Our Plans'},
  skip: {file: 'roz-budget-skip-ad', title: 'Skip Ad'},
  list: {file: 'roz-budget-the-list', title: 'The List'},
  talk: {file: 'roz-budget-we-need-to-talk', title: 'We Need to Talk'},
  drop: {file: 'roz-budget-the-drop', title: 'The Drop'},
  lineup: {file: 'roz-budget-the-lineup', title: 'The Lineup'},
  payday: {file: 'roz-budget-payday', title: 'Payday'},
};
const args = process.argv.slice(2);
const opt = (name) => (args.includes(name) ? args[args.indexOf(name) + 1] : undefined);
const draft = args.includes('--draft');
const encodeOnly = args.includes('--encode-only');
const drawOnly = args.includes('--draw-only');
const coversOnly = args.includes('--covers-only');
const ranges = opt('--frames')?.split(',').map((r) => r.split('-').map(Number));
const ctas = {soon: ['soon'], live: ['live'], both: ['soon', 'live']}[opt('--cta') ?? 'both'];
const films = args.filter((a) => a in FILMS);
const videos = path.resolve(draft ? 'out/draft' : '../videos');
const NAMES = {soon: 'coming-soon', live: 'on-google-play'};
const chromiumOptions = {gl: 'angle-egl'};
const scale = draft ? 0.5 : 2;
const pad = (f) => String(f).padStart(5, '0');
const ffmpeg = (a) => execFileSync('npx', ['remotion', 'ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', ...a], {stdio: ['ignore', 'inherit', 'inherit']});

const stamp = (frame) => {
  const ms = Math.round((frame / 60) * 1000);
  const part = (n, w = 2) => String(n).padStart(w, '0');
  return `${part(Math.floor(ms / 3600000))}:${part(Math.floor(ms / 60000) % 60)}:${part(Math.floor(ms / 1000) % 60)},${part(ms % 1000, 3)}`;
};

/** The text to paste under a post, from "Captions to paste" in the README. */
const caption = (title) => {
  const quote = readFileSync('../README.md', 'utf8').match(new RegExp(`^\\*\\*${title}\\*\\*\\n\\n((?:>.*\\n)+)`, 'm'));
  if (!quote) throw new Error(`The README has no caption for ${title}`);
  // A line that long was wrapped by the README; the short ones break where they should.
  const text = quote[1].replace(/^> ?/gm, '').trim().replace(/^(.{100,})\n(?=\S)/gm, '$1 ');
  const live = text.replace('Coming soon to Google Play', 'Free on Google Play');
  if (live === text) throw new Error(`The caption of ${title} does not say where to get the app`);
  return `UNTIL THE APP IS PUBLIC, with the "coming-soon" video:\n\n${text}\n\n\nFROM LAUNCH DAY ON, with the "on-google-play" video:\n\n${live}\n`;
};

let serveUrl;
/** Draws frames `from` to `to` (inclusive) into `dir`, in stretches so that the browser never grows old. */
const draw = async (film, cta, from, to, dir) => {
  serveUrl ??= await bundle({entryPoint: path.resolve('src/index.ts'), publicDir: path.resolve('public')});
  const inputProps = {cta};
  const composition = await selectComposition({serveUrl, id: film, inputProps, chromiumOptions});
  mkdirSync(dir, {recursive: true});
  const t0 = Date.now();
  for (let a = from; a <= to; a += 240) {
    await renderFrames({
      composition, serveUrl, inputProps, chromiumOptions, scale, muted: true, outputDir: null, imageFormat: 'jpeg', jpegQuality: draft ? 85 : 97,
      concurrency: draft ? 3 : 2, frameRange: [a, Math.min(to, a + 239)], timeoutInMilliseconds: 120000, onStart: () => {}, onFrameUpdate: () => {},
      onFrameBuffer: (buffer, frame) => {
        const file = path.join(dir, `${pad(frame)}.jpg`);
        rmSync(file, {force: true});
        writeFileSync(file, buffer);
      },
    });
    console.log(`${film} ${cta}: ${Math.min(to, a + 239) + 1 - from} of ${to + 1 - from} frames, ${Math.round((Date.now() - t0) / 1000)} s`);
  }
};

for (const film of films.length ? films : Object.keys(FILMS)) {
  const {T, S} = await load(`src/films/${film}/timeline.ts`);
  const {file, title} = FILMS[film];
  const last = T.total - 1;
  const split = Math.max(0, T.cta - 2);
  const root = path.resolve(draft ? 'out/draft-frames' : 'out/frames', film);
  const dir = (cta) => path.join(root, cta);
  const has = (cta) => existsSync(dir(cta)) && readdirSync(dir(cta)).length === T.total;
  mkdirSync(videos, {recursive: true});

  for (const cta of coversOnly ? [] : ctas) {
    // The first end card gets the whole film; the second borrows everything before the call to action.
    const shared = cta === ctas[0] ? 0 : split;
    if (!encodeOnly) {
      if (!ranges) rmSync(dir(cta), {recursive: true, force: true});
      for (const [a, b] of ranges ?? [[0, last]]) {
        const from = Math.max(shared, a);
        const to = Math.min(last, b);
        if (from <= to) await draw(film, cta, from, to, dir(cta));
      }
    }
    mkdirSync(dir(cta), {recursive: true});
    for (let f = 0; f < shared; f++) {
      const target = path.join(dir(cta), `${pad(f)}.jpg`);
      rmSync(target, {force: true});
      linkSync(path.join(dir(ctas[0]), `${pad(f)}.jpg`), target);
    }
    if (!has(cta)) throw new Error(`${film} ${cta}: ${readdirSync(dir(cta)).length} of ${T.total} frames`);
    if (drawOnly) continue;
    const out = path.join(videos, `${file}-${NAMES[cta]}.mp4`);
    ffmpeg([
      '-framerate', '60', '-i', path.join(dir(cta), '%05d.jpg'), '-i', `public/audio/${film}/mix.flac`,
      '-vf', `scale=${draft ? '540:960' : '1080:1920'}:flags=lanczos+accurate_rnd+full_chroma_int:in_color_matrix=bt601:in_range=full:out_color_matrix=bt709:out_range=tv,format=yuv420p`,
      '-c:v', 'libx264', '-preset', draft ? 'veryfast' : 'slow', // Dark scenes get extra bits (aq-mode 3), so that their gradients stay smooth.
      '-crf', draft ? '26' : '20', '-aq-mode', '3', '-maxrate', '20M', '-bufsize', '30M', '-profile:v', 'high', '-g', '120', '-bf', '2',
      '-color_range', 'tv', '-bsf:v', 'h264_metadata=colour_primaries=1:transfer_characteristics=1:matrix_coefficients=1',
      '-c:a', 'aac', '-b:a', '320k', '-ar', '48000', '-t', String(T.total / 60), '-movflags', '+faststart',
      '-metadata', 'title=Roz Budget', out,
    ]);
    console.log(`${path.relative('..', out)}  ${(statSync(out).size / 1e6).toFixed(1)} MB  ${(T.total / 60).toFixed(1)} s`);
  }
  if (!draft && !drawOnly) {
    ffmpeg(['-i', path.join(dir(ctas[0]), `${pad(T.cover)}.jpg`), '-vf', 'scale=1080:1920:flags=lanczos', '-frames:v', '1', '-update', '1', path.join(videos, `${file}-cover.png`)]);
    const captions = S.captions();
    writeFileSync(path.join(videos, `${file}.srt`), captions.map((c, i) => {
      const end = Math.min(captions[i + 1]?.from ?? T.total, Math.max(c.to + 12, c.from + 45));
      return `${i + 1}\n${stamp(c.from)} --> ${stamp(end)}\n${c.text}\n`;
    }).join('\n'));
    writeFileSync(path.join(videos, `${file}-caption.txt`), caption(title));
  }
}
if (serveUrl) rmSync(serveUrl, {recursive: true, force: true});
process.exit(0);
