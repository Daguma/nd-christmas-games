---
title: Contributing
sidebar_position: 4
---

# Contributing

## Branches

- The base branch is always `main`. Nobody commits directly to it.
- Every feature or fix gets its own branch, created from an up-to-date `main` and named `<type>/<short-slug>`:

```bash
git switch main
git pull
git switch -c feat/tailwind-web
```

## Commits

Commits follow [Conventional Commits](https://www.conventionalcommits.org):

```text
type(scope): subject
```

| Types | Meaning |
|---|---|
| `feat` | New behavior |
| `fix` | Bug fix |
| `docs` | Documentation only |
| `test` | Tests only |
| `refactor` | Code change without behavior change |
| `perf` | Performance improvement |
| `style` | Formatting, no code change |
| `build` | Build system or dependencies |
| `ci` | Continuous integration |
| `chore` | Maintenance |
| `revert` | Undo an earlier commit |

Common scopes: `web`, `api`, `docs`, `specs`, or a minigame id such as `MG-001`.

Examples: `feat(web): add tailwind`, `fix(api): allow CORS from the web app`, `feat(MG-001): score the carol round`.

Keep one reviewable work unit per commit, together with its tests and docs.

### Enforcement

`npm install` runs the `prepare` script, which installs [husky](https://typicode.github.io/husky/) git hooks. The `commit-msg` hook runs [commitlint](https://commitlint.js.org) with `@commitlint/config-conventional` (see `commitlint.config.mjs`) and rejects any message that does not follow the convention. Check a message manually with:

```bash
echo "feat(web): add tailwind" | npx commitlint
```

## Pull requests

When the branch is done, it is pushed and whoever pushed it says it is ready:

```bash
git push -u origin feat/tailwind-web
```

The project owner opens the pull request to `main`, reviews the changes and merges it. AI agents only push the branch and report the compare link; they never merge or push to `main`.

After a branch is merged into `main`, delete it locally and on origin. Never leave merged or unused branches:

```bash
git switch main
git pull
git branch -d feat/tailwind-web
git push origin --delete feat/tailwind-web
```

## Documentation deployment

Every push to `main` (including merged pull requests) builds this site and publishes it to <https://daguma.github.io/nd-christmas-games/> through the `Deploy docs` workflow. The repository must have **Settings → Pages → Source** set to **GitHub Actions**.
