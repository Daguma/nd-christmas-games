#!/usr/bin/env node
// Cross-platform launcher for the Maven wrapper, used by the Nx targets in project.json
// (Nx runs commands through cmd.exe on Windows and sh elsewhere).
import { spawnSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const apiDir = join(dirname(fileURLToPath(import.meta.url)), '..');
const isWindows = process.platform === 'win32';
const command = isWindows ? 'mvnw.cmd' : './mvnw';

const result = spawnSync(command, process.argv.slice(2), {
  cwd: apiDir,
  stdio: 'inherit',
  shell: isWindows,
});

if (result.error) {
  console.error(result.error.message);
  process.exit(1);
}
process.exit(result.status ?? 1);
