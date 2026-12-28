import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { cpSync, existsSync, mkdtempSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const repoRoot = resolve(here, '..', '..', '..');
const bin = join(repoRoot, 'tools', 'spec-cli', 'bin', 'spec-new.mjs');

const USAGE = [
  'Usage: npm run spec:new -- "<short description>" [--title "<title>"] [--slug <slug>]',
  '',
  'Creates specs/minigames/<NNN>-<slug>/ with spec.md, plan.md and tasks.md from specs/_templates/minigame.',
].join('\n');

function sandbox() {
  const dir = mkdtempSync(join(tmpdir(), 'spec-new-'));
  cpSync(join(repoRoot, 'specs', '_templates'), join(dir, 'specs', '_templates'), { recursive: true });
  return dir;
}

function run(cwd, ...args) {
  const r = spawnSync(process.execPath, [bin, ...args], { cwd, encoding: 'utf8' });
  return { code: r.status, stdout: r.stdout, stderr: r.stderr };
}

const minigames = (dir) => {
  const p = join(dir, 'specs', 'minigames');
  return existsSync(p) ? readdirSync(p).sort() : [];
};

test('creates a numbered spec folder with spec, plan and tasks from a description', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));

  const r = run(dir, 'Adivina el villancico tarareado por otro jugador');

  assert.equal(r.code, 0);
  assert.equal(r.stderr, '');
  assert.deepEqual(minigames(dir), ['001-adivina-el-villancico-tarareado-por']);
  const folder = 'specs/minigames/001-adivina-el-villancico-tarareado-por';
  assert.equal(
    r.stdout,
    [
      `Created ${folder}/spec.md`,
      `Created ${folder}/plan.md`,
      `Created ${folder}/tasks.md`,
      '',
      `Next: complete ${folder}/spec.md (or run the /new-minigame-spec AI command to draft it).`,
      '',
    ].join('\n'),
  );
  const spec = readFileSync(join(dir, folder, 'spec.md'), 'utf8');
  assert.match(spec, /^# MG-001: Adivina el villancico tarareado por$/m);
  assert.match(spec, /Adivina el villancico tarareado por otro jugador/);
  assert.match(spec, /^status: draft$/m);
  assert.doesNotMatch(spec, /__[A-Z]+__/);
  for (const f of ['plan.md', 'tasks.md']) {
    const body = readFileSync(join(dir, folder, f), 'utf8');
    assert.match(body, /MG-001/);
    assert.doesNotMatch(body, /__[A-Z]+__/);
  }
});

test('uses the next free number after existing minigame specs', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  mkdirSync(join(dir, 'specs', 'minigames', '001-snowball-fight'), { recursive: true });
  mkdirSync(join(dir, 'specs', 'minigames', '004-gift-hunt'), { recursive: true });

  const r = run(dir, 'Reindeer race', '--slug', 'reindeer-race', '--title', 'Carrera de renos');

  assert.equal(r.code, 0);
  assert.deepEqual(minigames(dir), ['001-snowball-fight', '004-gift-hunt', '005-reindeer-race']);
  const spec = readFileSync(join(dir, 'specs/minigames/005-reindeer-race/spec.md'), 'utf8');
  assert.match(spec, /^# MG-005: Carrera de renos$/m);
});

test('slug strips accents and symbols', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));

  const r = run(dir, '¡Árbol de Navidad: decóralo!');

  assert.equal(r.code, 0);
  assert.deepEqual(minigames(dir), ['001-arbol-de-navidad-decoralo']);
});

test('rejects a missing description without creating anything', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));

  for (const args of [[], ['   ']]) {
    const r = run(dir, ...args);
    assert.equal(r.code, 1);
    assert.equal(r.stdout, '');
    assert.equal(r.stderr, `Error: a short description of the minigame is required.\n\n${USAGE}\n`);
    assert.deepEqual(minigames(dir), []);
  }
});

test('rejects an existing slug and leaves existing files untouched', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const existing = join(dir, 'specs', 'minigames', '001-gift-hunt');
  mkdirSync(existing, { recursive: true });
  writeFileSync(join(existing, 'spec.md'), 'original');

  const r = run(dir, 'Another gift hunt', '--slug', 'gift-hunt');

  assert.equal(r.code, 1);
  assert.equal(r.stdout, '');
  assert.equal(r.stderr, 'Error: a minigame spec with slug "gift-hunt" already exists: specs/minigames/001-gift-hunt\n');
  assert.deepEqual(minigames(dir), ['001-gift-hunt']);
  assert.equal(readFileSync(join(existing, 'spec.md'), 'utf8'), 'original');
});

test('rejects an unknown option', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));

  const r = run(dir, 'Snow game', '--players', '4');

  assert.equal(r.code, 1);
  assert.equal(r.stderr, `Error: unknown option "--players".\n\n${USAGE}\n`);
  assert.deepEqual(minigames(dir), []);
});

for (const args of [['Snow game', '--slug'], ['Snow game', '--title'], ['Snow game', '--slug', '--title', 'X']]) {
  test(`rejects an option without a value: ${args.slice(1).join(' ')}`, (t) => {
    const dir = sandbox();
    t.after(() => rmSync(dir, { recursive: true, force: true }));

    const r = run(dir, ...args);

    assert.equal(r.code, 1);
    assert.equal(r.stdout, '');
    assert.equal(r.stderr, `Error: option "${args[1]}" requires a value.\n\n${USAGE}\n`);
    assert.deepEqual(minigames(dir), []);
  });
}

test('prints usage with --help', (t) => {
  const dir = sandbox();
  t.after(() => rmSync(dir, { recursive: true, force: true }));

  const r = run(dir, '--help');

  assert.equal(r.code, 0);
  assert.equal(r.stdout, `${USAGE}\n`);
  assert.equal(r.stderr, '');
});
