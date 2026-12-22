// Prints a film's sound cue sheet as JSON, straight from the timeline its pictures use: node scripts/cues.mjs leak
import {load} from './lib.mjs';

const {CUES} = await load(`src/films/${process.argv[2]}/cues.ts`);
console.log(JSON.stringify(CUES));
