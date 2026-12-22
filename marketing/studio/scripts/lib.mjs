import {build} from 'esbuild';
import {mkdtempSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import path from 'node:path';
import {pathToFileURL} from 'node:url';

/** Loads a TypeScript module of the films (timelines, cue sheets) into Node. */
export const load = async (file) => {
  const dir = mkdtempSync(path.join(tmpdir(), 'films-'));
  const outfile = path.join(dir, 'module.mjs');
  await build({entryPoints: [file], bundle: true, format: 'esm', platform: 'node', outfile, logLevel: 'error'});
  const module = await import(pathToFileURL(outfile));
  rmSync(dir, {recursive: true});
  return module;
};
