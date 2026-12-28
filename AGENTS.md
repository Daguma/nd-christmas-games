# Agent guide

- This is an Nx monorepo: `apps/web` (Angular 22), `apps/api` (Spring Boot 4.2, Java 25, Maven wrapper), `apps/docs` (Docusaurus), `specs/` (SDD), `tools/spec-cli`.
- Follow Spec-Driven Development: read `specs/constitution.md` and `specs/README.md` before changing behavior. No minigame code without an approved spec in `specs/minigames/`.
- New minigame spec: `npm run spec:new -- "<description>"`, or the `/new-minigame-spec` command.
- Run checks with Nx: `npx nx test <project>`, `npx nx build <project>`, `npx nx lint web`.
- Test first; keep each task in one focused commit (`feat(MG-NNN): ...`).
- Repository artifacts (code, specs, docs, commits) are written in English.

## Git workflow

- The base branch is always `main`. Never commit directly to `main`.
- Start every feature or fix on its own branch from an up-to-date `main`, named `<type>/<short-slug>` (e.g. `feat/tailwind-web`, `fix/api-cors`).
- Commits follow Conventional Commits: `type(scope): subject`. Types: `feat`, `fix`, `docs`, `chore`, `refactor`, `test`, `build`, `ci`, `perf`, `style`, `revert`. Scopes: `web`, `api`, `docs`, `specs`, `MG-NNN`. A husky `commit-msg` hook runs commitlint and rejects anything else.
- One reviewable work unit per commit, including its tests and docs.
- When the branch is done and checked, push it and tell the user it is ready, with its compare link. The user opens the pull request, reviews it and merges it. Agents never open PRs, merge, or push to `main`.
- After a branch is merged into `main`, delete it locally and on origin. Never leave merged or unused branches.
- Every change on `main` deploys the docs site to GitHub Pages (`.github/workflows/deploy-docs.yml`).
