const FPS = 60;

/** A stretch between two breaths: words `from` up to `to`, cut from the line's file between seconds `a` and `b`. */
export type VoPhrase = {from: number; to: number; a: number; b: number};
/** One recorded line, as `choose.py` writes it: when each word is heard, in seconds from the start of its file. */
export type VoLine = {id: string; text: string; dur: number; words: {w: string; s: number; e: number}[]; phrases: VoPhrase[]};

/**
 * When something is heard, in frames: a number is where the phrase's first word starts, a pair is where one word of it
 * lands (["done", 180]), and null keeps the narrator's own pause.
 */
export type Start = number | [string, number] | null;
/** One start for a whole line, or one for each of its phrases: that is how a list of words lands on the beat. */
export type Starts = Record<string, Start | Start[]>;

const plain = (w: string) => w.toLowerCase().replace(/[^a-z0-9$.]/g, '').replace(/\.+$/, '');

/** Looks up when words are spoken, so pictures land on the voice and follow it when a line is re-recorded. */
export class Script {
  private readonly lines = new Map<string, {w: string; from: number; to: number}[]>();
  /** What the mixer plays: which part of which file, and the frame it starts at. */
  readonly cues: {id: string; a: number; b: number; f: number}[] = [];
  private readonly phrases: {w: string; from: number; to: number}[][] = [];

  constructor(vo: VoLine[], starts: Starts) {
    for (const l of vo) {
      const start = starts[l.id];
      if (start === undefined) throw new Error(`No start for voice line ${l.id}`);
      const list = (Array.isArray(start) && typeof start[0] !== 'string' ? start : [start]) as Start[];
      if (list.length > l.phrases.length) throw new Error(`${l.id} has ${l.phrases.length} phrases, not ${list.length}`);
      const words: {w: string; from: number; to: number}[] = [];
      // How far the current phrase has moved: frames = seconds * 60 + shift.
      let shift = 0;
      l.phrases.forEach((p, i) => {
        const at = list[i] ?? null;
        if (typeof at === 'number') shift = at - l.words[p.from].s * FPS;
        else if (at) {
          const word = l.words.slice(p.from, p.to).find((w) => plain(w.w) === plain(at[0]));
          if (!word) throw new Error(`"${at[0]}" is not in phrase ${i + 1} of ${l.id}`);
          shift = at[1] - word.s * FPS;
        }
        this.cues.push({id: l.id, a: p.a, b: p.b, f: p.a * FPS + shift});
        const said = l.words.slice(p.from, p.to).map((w) => ({w: w.w, from: w.s * FPS + shift, to: w.e * FPS + shift}));
        words.push(...said);
        this.phrases.push(said);
      });
      this.lines.set(l.id, words);
    }
  }

  /** One caption per phrase, for the subtitle file. */
  captions() {
    return this.cues.map((c, i) => {
      const words = [...this.phrases[i]];
      return {text: words.map((w) => w.w).join(' '), from: words[0].from, to: words[words.length - 1].to};
    });
  }

  private find(id: string, word?: string, nth = 0) {
    const words = this.lines.get(id);
    if (!words) throw new Error(`No voice line ${id}`);
    if (word === undefined) return words;
    const hit = words.filter((x) => plain(x.w) === plain(word))[nth];
    if (!hit) throw new Error(`"${word}" (${nth}) is not in ${id}`);
    return [hit];
  }

  /** Every word of a line, with the frames it is heard between. */
  said(id: string) {
    return this.find(id);
  }

  /** How wide a mouth speaking these lines is open at frame `f`, 0…1: it opens on every syllable. */
  mouth(ids: string[], f: number) {
    for (const id of ids) {
      for (const {w, from, to} of this.find(id)) {
        if (f < from - 1 || f > to + 1) continue;
        const beats = Math.max(1, (w.toLowerCase().replace(/e$/, '').match(/[aeiouy]+/g) ?? []).length);
        const t = Math.max(0, Math.min(1, (f - from) / Math.max(1, to - from)));
        return Math.abs(Math.sin(Math.PI * beats * t)) * (0.62 + 0.38 * Math.abs(Math.sin(from * 1.7)));
      }
    }
    return 0;
  }

  /** The frame at which `word` (its `nth` occurrence) starts in line `id`, or the line itself. */
  at(id: string, word?: string, nth = 0) {
    return Math.round(this.find(id, word, nth)[0].from);
  }

  /** The frame at which it ends. */
  end(id: string, word?: string, nth = 0) {
    return Math.round(this.find(id, word, nth).at(-1)!.to);
  }
}
