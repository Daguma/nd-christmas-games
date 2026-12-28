# 🎄 nd-christmas-games

Christmas minigames to play together as a family on phones, tablets and computers.

Nx monorepo:

| Path | What | Stack |
|---|---|---|
| `apps/web` | Responsive, accessible web app | Angular 22 |
| `apps/api` | Minigame catalog and game API | Spring Boot 4.2, Java 25 (LTS), Maven |
| `apps/docs` | Documentation site (also publishes `specs/`) | Docusaurus 3 |
| `specs/` | Spec-Driven Development: constitution, templates, minigame specs | Markdown |
| `tools/spec-cli` | `npm run spec:new` scaffolding command | Node.js |

## Requirements

- Node.js 22+ (npm 10+)
- JDK 25 (`JAVA_HOME` set); Maven is provided by `apps/api/mvnw`

## Getting started

```bash
npm install
npm run api      # Spring Boot on http://localhost:8080
npm start        # Angular on http://localhost:4200 (proxies /api to :8080)
npm run docs     # Docusaurus on http://localhost:3000
```

Other commands:

```bash
npm test         # all tests (nx run-many -t test)
npm run build    # all builds
npm run lint
npm run graph    # Nx project graph
```

## Creating a new minigame (SDD)

```bash
npm run spec:new -- "Guess the Christmas carol someone is humming"
```

Creates `specs/minigames/NNN-<slug>/{spec,plan,tasks}.md`. With an AI agent, use
`/new-minigame-spec <description>` (Claude Code or Pi) to draft the full spec.
See [specs/README.md](specs/README.md) for the workflow.

## Git workflow

- `main` is the base branch; work happens on a branch from `main` named `<type>/<short-slug>` (e.g. `feat/tailwind-web`).
- Commits follow [Conventional Commits](https://www.conventionalcommits.org): `type(scope): subject`, e.g. `feat(web): add tailwind`. A husky `commit-msg` hook (installed by `npm install`) runs commitlint and rejects invalid messages.
- One reviewable work unit per commit, with its tests and docs.
- When the branch is done, it is pushed; the owner opens the PR, reviews and merges it.
- Changes on `main` deploy the docs to GitHub Pages.

See the [contributing guide](apps/docs/docs/contributing.md) for details.
