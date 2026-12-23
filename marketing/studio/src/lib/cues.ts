/** One sound: what, when (frame), how loud (dB) and an optional variation. */
export type Cue = {sound: string; f: number; gain: number; pitch?: number; pan?: number; len?: number; n?: number; far?: boolean};

export type CueSheet = {
  film: string;
  frames: number;
  vo: {id: string; a: number; b: number; f: number}[];
  music: Record<string, number | number[] | string>;
  sfx: Cue[];
};
