#!/usr/bin/env node
// Cross-platform launcher for the Maven wrapper, used by the Nx targets in project.json
// (Nx runs commands through cmd.exe on Windows and sh elsewhere).
import { spawnSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const apiDir = join(dirname(fileURLToPath(import.meta.url)), '..');
const isWindows = process.platform === 'win32';
const args = process.argv.slice(2);
const options = { cwd: apiDir, stdio: 'inherit' };

/**
 * Quotes one argument for `mvnw.cmd`. It is parsed by cmd.exe (again by each batch file that
 * forwards %*) and finally by the JVM:
 * - inside double quotes spaces and & | < > ^ ( ) are literal; a literal quote is written "" so
 *   cmd stays inside the quoted section, and the backslashes before a quote are doubled;
 * - cmd.exe expands %VAR% even inside quotes, so each % is emitted outside them as ^%.
 */
function quoteForCmd(arg) {
  if (/^[\w./\\:-]+$/.test(arg)) return arg;
  if (/[\r\n]/.test(arg)) {
    console.error('Arguments with line breaks cannot be passed to mvnw.cmd.');
    process.exit(1);
  }
  const escaped = arg.replace(/(\\*)"/g, '$1$1""').replace(/(\\+)$/, '$1$1');
  // A function replacer keeps the replacement literal; backslashes before a % need doubling too.
  return `"${escaped.replace(/(\\*)%/g, (_, slashes) => `${slashes}${slashes}"^%"`)}"`;
}

// Windows needs a shell to run a .cmd file, so the command line is built and quoted here.
const result = isWindows
  ? spawnSync(['mvnw.cmd', ...args.map(quoteForCmd)].join(' '), { ...options, shell: true })
  : spawnSync('./mvnw', args, options);

if (result.error) {
  console.error(result.error.message);
  process.exit(1);
}
process.exit(result.status ?? 1);
