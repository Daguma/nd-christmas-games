# Agent guide

- This is an Nx monorepo: `apps/web` (Angular 22), `apps/api` (Spring Boot 4.2, Java 25, Maven wrapper), `apps/docs` (Docusaurus), `specs/` (SDD), `tools/spec-cli`.
- Follow Spec-Driven Development: read `specs/constitution.md` and `specs/README.md` before changing behavior. No minigame code without an approved spec in `specs/minigames/`.
- New minigame spec: `npm run spec:new -- "<description>"`, or the `/new-minigame-spec` command.
- Run checks with Nx: `npx nx test <project>`, `npx nx build <project>`, `npx nx lint web`.
- Test first; keep each task in one focused commit (`feat(MG-NNN): ...`).
- Repository artifacts (code, specs, docs, commits) are written in English.
