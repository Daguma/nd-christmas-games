import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

export const USAGE = [
  'Usage: npm run spec:new -- "<short description>" [--title "<title>"] [--slug <slug>]',
  '',
  'Creates specs/minigames/<NNN>-<slug>/ with spec.md, plan.md and tasks.md from specs/_templates/minigame.',
].join('\n');

const TEMPLATE_FILES = ['spec.md', 'plan.md', 'tasks.md'];
const SLUG_WORDS = 5;

export function slugify(text) {
  return text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, ' ')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, SLUG_WORDS)
    .join('-');
}

function titleFromSlugSource(description) {
  const words = description.trim().split(/\s+/).slice(0, SLUG_WORDS).join(' ');
  const clean = words.replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu, '');
  return clean.charAt(0).toUpperCase() + clean.slice(1);
}

function parseArgs(argv) {
  const opts = { positional: [], title: undefined, slug: undefined, help: false };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === '--help' || arg === '-h') opts.help = true;
    else if (arg === '--title' || arg === '--slug') {
      const value = argv[i + 1];
      if (value === undefined || value.startsWith('--')) {
        return { error: `option "${arg}" requires a value.`, withUsage: true };
      }
      opts[arg.slice(2)] = value;
      i++;
    } else if (arg.startsWith('--')) return { error: `unknown option "${arg}".`, withUsage: true };
    else opts.positional.push(arg);
  }
  return opts;
}

function nextNumber(minigamesDir) {
  if (!existsSync(minigamesDir)) return 1;
  const used = readdirSync(minigamesDir)
    .map((name) => /^(\d{3})-/.exec(name))
    .filter(Boolean)
    .map((m) => Number(m[1]));
  return used.length ? Math.max(...used) + 1 : 1;
}

function render(template, values) {
  return template.replace(/__([A-Z]+)__/g, (match, key) => (key in values ? values[key] : match));
}

/**
 * CLI entry point. Returns the process exit code.
 * @param {string[]} argv
 * @param {{ cwd: string, stdout: (s: string) => void, stderr: (s: string) => void, now?: Date }} io
 */
export function main(argv, io) {
  const fail = (message, withUsage = false) => {
    io.stderr(`Error: ${message}\n${withUsage ? `\n${USAGE}\n` : ''}`);
    return 1;
  };

  const opts = parseArgs(argv);
  if (opts.error) return fail(opts.error, opts.withUsage);
  if (opts.help) {
    io.stdout(`${USAGE}\n`);
    return 0;
  }

  const description = opts.positional.join(' ').trim();
  if (!description) return fail('a short description of the minigame is required.', true);

  const slug = slugify(opts.slug ?? description);
  if (!slug) return fail('could not derive a slug from the description; pass --slug <slug>.', true);
  const title = (opts.title ?? '').trim() || titleFromSlugSource(description);

  const specsDir = join(io.cwd, 'specs');
  const templatesDir = join(specsDir, '_templates', 'minigame');
  const minigamesDir = join(specsDir, 'minigames');
  if (!existsSync(templatesDir)) return fail('templates not found at specs/_templates/minigame. Run from the repository root.');

  if (existsSync(minigamesDir)) {
    const clash = readdirSync(minigamesDir).find((name) => name.replace(/^\d{3}-/, '') === slug);
    if (clash) return fail(`a minigame spec with slug "${slug}" already exists: specs/minigames/${clash}`);
  }

  const number = String(nextNumber(minigamesDir)).padStart(3, '0');
  const folderName = `${number}-${slug}`;
  const folder = join(minigamesDir, folderName);
  const values = {
    NUMBER: number,
    SLUG: slug,
    TITLE: title.replace(/"/g, "'"),
    DESCRIPTION: description,
    DATE: (io.now ?? new Date()).toISOString().slice(0, 10),
  };

  const rendered = TEMPLATE_FILES.map((file) => [file, render(readFileSync(join(templatesDir, file), 'utf8'), values)]);
  mkdirSync(folder, { recursive: true });
  const relFolder = `specs/minigames/${folderName}`;
  const lines = [];
  for (const [file, content] of rendered) {
    writeFileSync(join(folder, file), content, { flag: 'wx' });
    lines.push(`Created ${relFolder}/${file}`);
  }
  lines.push('', `Next: complete ${relFolder}/spec.md (or run the /new-minigame-spec AI command to draft it).`, '');
  io.stdout(lines.join('\n'));
  return 0;
}
