import type {FloatTex} from '../lib/gl';

const INF = 1e20;

/** One pass of Felzenszwalb & Huttenlocher's exact squared distance transform. */
const edt1d = (f: Float64Array, d: Float64Array, v: Int32Array, z: Float64Array, n: number) => {
  v[0] = 0;
  z[0] = -INF;
  z[1] = INF;
  let k = 0;
  for (let q = 1; q < n; q++) {
    let s: number;
    do {
      const r = v[k];
      s = (f[q] - f[r] + q * q - r * r) / (q - r) / 2;
    } while (s <= z[k] && --k > -1);
    k++;
    v[k] = q;
    z[k] = s;
    z[k + 1] = INF;
  }
  k = 0;
  for (let q = 0; q < n; q++) {
    while (z[k + 1] < q) k++;
    const r = v[k];
    d[q] = f[r] + (q - r) * (q - r);
  }
};

const edt = (grid: Float64Array, w: number, h: number) => {
  const n = Math.max(w, h);
  const f = new Float64Array(n);
  const d = new Float64Array(n);
  const v = new Int32Array(n);
  const z = new Float64Array(n + 1);
  for (let x = 0; x < w; x++) {
    for (let y = 0; y < h; y++) f[y] = grid[y * w + x];
    edt1d(f, d, v, z, h);
    for (let y = 0; y < h; y++) grid[y * w + x] = d[y];
  }
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) f[x] = grid[y * w + x];
    edt1d(f, d, v, z, w);
    for (let x = 0; x < w; x++) grid[y * w + x] = Math.sqrt(d[x]);
  }
};

/** Signed distance to an outline in pixels, negative inside, from how much of each pixel the shape covers. */
const signed = (n: number, w: number, h: number, cover: (i: number) => number) => {
  const out = new Float64Array(n);
  const inn = new Float64Array(n);
  for (let i = 0; i < n; i++) {
    const v = cover(i);
    // Antialiased pixels place the edge inside the pixel instead of on its border.
    out[i] = v >= 1 ? 0 : v <= 0 ? INF : Math.max(0, 0.5 - v) ** 2;
    inn[i] = v >= 1 ? INF : v <= 0 ? 0 : Math.max(0, v - 0.5) ** 2;
  }
  edt(out, w, h);
  edt(inn, w, h);
  for (let i = 0; i < n; i++) out[i] -= inn[i];
  return out;
};

/** Surface tension: shrinks the shape by `r` pixels and grows it back, which leaves no corner sharper than that. */
const rounded = (sd: Float64Array, w: number, h: number, r: number) => {
  const core = signed(sd.length, w, h, (i) => Math.max(0, Math.min(1, 0.5 - sd[i] - r)));
  for (let i = 0; i < core.length; i++) core[i] -= r;
  return core;
};

/**
 * Blows the shape up like a balloon: solves ∇²u = −1 inside it with u = 0 on its outline. With
 * thickness² = 2u a straight stroke becomes a round tube and junctions swell, with no creases.
 */
const inflate = (sd: Float64Array, w: number, h: number) => {
  const u = new Float32Array(w * h);
  const red: number[] = [];
  const black: number[] = [];
  for (let y = 1; y < h - 1; y++) {
    for (let x = 1; x < w - 1; x++) if (sd[y * w + x] < 0) ((x + y) & 1 ? red : black).push(y * w + x);
  }
  const sweep = (list: number[], omega: number) => {
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      u[p] += omega * ((u[p - 1] + u[p + 1] + u[p - w] + u[p + w] + 1) / 4 - u[p]);
    }
  };
  for (let k = 0; k < 150; k++) {
    sweep(red, 1.88);
    sweep(black, 1.88);
  }
  return u;
};

const blur = (a: Float32Array, w: number, h: number, sigma: number) => {
  const r = Math.ceil(sigma * 3);
  const kernel = Array.from({length: 2 * r + 1}, (_, i) => Math.exp(-((i - r) ** 2) / (2 * sigma * sigma)));
  const sum = kernel.reduce((x, y) => x + y, 0);
  const t = new Float32Array(w * h);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      let v = 0;
      for (let i = -r; i <= r; i++) v += kernel[i + r] * a[y * w + Math.min(w - 1, Math.max(0, x + i))];
      t[y * w + x] = v / sum;
    }
  }
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      let v = 0;
      for (let i = -r; i <= r; i++) v += kernel[i + r] * t[Math.min(h - 1, Math.max(0, y + i)) * w + x];
      a[y * w + x] = v / sum;
    }
  }
};

export type ShapeField = FloatTex & {
  /** Size of the texture in ems: distances in the field are in ems too. */
  emW: number;
  emH: number;
};

/** Typical stroke half-width, in ems: how steeply the balloon falls off outside the outline. */
export const EDGE_SLOPE = 0.1;

/** The smallest radius liquid allows itself, in ems. The font's own corners would stick out as thorns. */
const ROUND = 0.055;

const cache = new Map<string, ShapeField>();

/**
 * Turns anything drawn on a canvas into a field the liquid shader can raymarch.
 * Channels: signed distance (negative inside), balloon height² / 2, and its x and y slopes, in ems.
 */
const field = (key: string, w: number, h: number, px: number, draw: (ctx: CanvasRenderingContext2D) => void): ShapeField => {
  const hit = cache.get(key);
  if (hit) return hit;
  const c = document.createElement('canvas');
  c.width = w;
  c.height = h;
  const ctx = c.getContext('2d', {willReadFrequently: true})!;
  ctx.fillStyle = '#fff';
  draw(ctx);
  const a = ctx.getImageData(0, 0, w, h).data;
  const n = w * h;
  const out = rounded(signed(n, w, h, (i) => a[i * 4 + 3] / 255), w, h, ROUND * px);
  const u = inflate(out, w, h);
  for (let i = 0; i < n; i++) u[i] = out[i] < 0 ? u[i] / (px * px) : (-EDGE_SLOPE * out[i]) / px;
  blur(u, w, h, px * 0.012);
  const data = new Float32Array(n * 4);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const i = y * w + x;
      data[i * 4] = out[i] / px;
      data[i * 4 + 1] = u[i];
      data[i * 4 + 2] = ((u[y * w + Math.min(w - 1, x + 1)] - u[y * w + Math.max(0, x - 1)]) / 2) * px;
      data[i * 4 + 3] = ((u[Math.max(0, y - 1) * w + x] - u[Math.min(h - 1, y + 1) * w + x]) / 2) * px;
    }
  }
  const f: ShapeField = {key, data, width: w, height: h, channels: 4, emW: w / px, emH: h / px};
  cache.set(key, f);
  return f;
};

/** One line of text, centred on its cap height. The em is `px` pixels tall; `pad` ems surround it. */
export const textField = (text: string, font: string, weight: number, tracking = -0.04, px = 240, pad = 0.5): ShapeField => {
  const key = `${text}|${font}|${weight}|${tracking}|${px}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const probe = document.createElement('canvas').getContext('2d')!;
  const setup = (ctx: CanvasRenderingContext2D) => {
    ctx.font = `${weight} ${px}px "${font}"`;
    ctx.letterSpacing = `${tracking * px}px`;
    ctx.textBaseline = 'alphabetic';
  };
  setup(probe);
  const width = probe.measureText(text).width - tracking * px;
  const cap = probe.measureText('8').actualBoundingBoxAscent;
  return field(key, Math.ceil(width + 2 * pad * px), Math.ceil(cap + 2 * pad * px), px, (ctx) => {
    setup(ctx);
    ctx.fillText(text, pad * px, pad * px + cap);
  });
};
