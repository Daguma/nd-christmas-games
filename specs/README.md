---
title: Spec-Driven Development
sidebar_position: 0
slug: /
---

# Spec-Driven Development (SDD)

Every minigame starts as a spec. Code follows the spec, never the other way around.

## Layout

```text
specs/
├── constitution.md              # project-wide principles
├── _templates/minigame/         # spec, plan and tasks templates
└── minigames/
    └── NNN-<slug>/
        ├── spec.md              # WHAT and WHY (user stories, acceptance criteria)
        ├── plan.md              # HOW (front, back, tests)
        └── tasks.md             # ordered, test-first tasks
```

Each minigame gets a stable id `MG-NNN` used in the API catalog, routes, tests and commits.

## Workflow

1. **Specify** – create the spec from a short description:

   ```bash
   npm run spec:new -- "Guess the Christmas carol someone is humming"
   npm run spec:new -- "Reindeer race" --title "Reindeer race" --slug reindeer-race
   ```

   This scaffolds `specs/minigames/NNN-<slug>/` with `status: draft`.
   To have an AI agent draft the whole spec, use the `/new-minigame-spec <description>` command
   (available for Claude Code in `.claude/commands/` and Pi in `.pi/prompts/`).

2. **Clarify** – resolve every `[NEEDS CLARIFICATION: ...]` with the team. Set `status: approved`.
3. **Plan** – fill `plan.md` respecting the [constitution](./constitution.md).
4. **Tasks** – break the plan into `tasks.md`, each linked to acceptance criteria.
5. **Implement** – one task at a time, test first, one commit per task (`feat(MG-NNN): ...`).
6. **Document** – the spec is published automatically in the docs site under *Specs*.

## Status values

| Status | Meaning |
|---|---|
| `draft` | Being written, may contain open questions |
| `approved` | Spec agreed, ready for planning |
| `in-progress` | Being implemented |
| `done` | Released |
