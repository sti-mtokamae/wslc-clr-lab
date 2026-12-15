import { build } from 'esbuild';
import { mkdir } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const [entry, output] = process.argv.slice(2);
if (!entry || !output) throw new Error('Usage: build-host.mjs <entry> <output>');
await mkdir(path.dirname(path.resolve(output)), { recursive: true });
await build({ entryPoints: [path.resolve(entry)], outfile: path.resolve(output), bundle: true,
  format: 'iife', platform: 'browser', sourcemap: true,
  nodePaths: [fileURLToPath(new URL('./node_modules', import.meta.url))],
  define: { 'process.env.NODE_ENV': '"development"' } });
