// Runs the launcher against a stub Maven wrapper and checks the arguments that reach the program.
// The Windows stub mirrors the real chain: mvnw.cmd forwards %* inside a parenthesized block
// to mvn.cmd, which forwards %* to the JVM.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, copyFileSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { fileURLToPath } from 'node:url';

let root;

before(() => {
  root = mkdtempSync(join(tmpdir(), 'mvnw test '));
  mkdirSync(join(root, 'scripts'));
  copyFileSync(fileURLToPath(new URL('./mvnw.mjs', import.meta.url)), join(root, 'scripts', 'mvnw.mjs'));
  writeFileSync(
    join(root, 'print.mjs'),
    'console.log(JSON.stringify(process.argv.slice(2)));\nprocess.exit(Number(process.env.STUB_EXIT ?? 0));\n',
  );
  writeFileSync(join(root, 'mvnw.cmd'), '@IF NOT "x"=="" ("%~dp0mvn.cmd" %*)\r\n');
  writeFileSync(join(root, 'mvn.cmd'), `@"${process.execPath}" "%~dp0print.mjs" %*\r\n`);
  writeFileSync(join(root, 'mvnw'), `#!/bin/sh\nexec "${process.execPath}" "$(dirname "$0")/print.mjs" "$@"\n`);
  chmodSync(join(root, 'mvnw'), 0o755);
});

after(() => rmSync(root, { recursive: true, force: true }));

function launch(args, env = {}) {
  return spawnSync(process.execPath, [join(root, 'scripts', 'mvnw.mjs'), ...args], {
    encoding: 'utf8',
    env: { ...process.env, ...env },
  });
}

function assertForwards(args) {
  const result = launch(args);
  assert.equal(result.status, 0, result.stderr);
  assert.deepEqual(JSON.parse(result.stdout), args);
}

test('forwards the arguments of the Nx targets unchanged', () => {
  assertForwards(['spring-boot:run']);
  assertForwards(['-B', '-DskipTests', 'package']);
  assertForwards(['-B', 'test']);
});

test('forwards arguments containing spaces', () => {
  assertForwards(['-Dname=Santa Claus', '  padded  ', '']);
});

test('forwards arguments containing cmd metacharacters', () => {
  assertForwards(['a&b', 'a|b', 'a<b>c', 'a^b', '(a)', 'a)b', 'a!b', 'a,b;c=d', '-Dtest=Foo*#bar?']);
});

test('forwards percent signs without expanding variables', () => {
  assertForwards(['%PATH%', '100%', '%%', 'a %OS% & b']);
});

test('forwards quotes and backslashes', () => {
  assertForwards(['say "hi"', '"a & b"', 'C:\\some dir\\', 'x\\"y', '"', 'C:\\%x\\', '"&|"']);
});

test('propagates the exit code of Maven', () => {
  assert.equal(launch(['-B', 'test'], { STUB_EXIT: '3' }).status, 3);
});
