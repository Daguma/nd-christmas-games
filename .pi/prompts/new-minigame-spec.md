---
description: Draft a new minigame spec (SDD) from a short description
argument-hint: "<short description of the minigame>"
---

You are writing a Spec-Driven Development spec for a new Christmas family minigame in this repository.

Minigame idea: $ARGUMENTS

Steps:

1. Read `specs/README.md`, `specs/constitution.md` and `specs/_templates/minigame/spec.md`.
2. Run `npm run spec:new -- "$ARGUMENTS"` from the repository root and note the folder it creates.
   If it fails because the slug exists, stop and report the existing spec instead of overwriting it.
3. Fill the generated `spec.md`, replacing every TODO:
   - Describe WHAT and WHY only. No frameworks, components, endpoints or code.
   - Write user stories (US1, US2, ...) and Given/When/Then acceptance criteria (AC1, AC2, ...) linked to them; each criterion must be verifiable by a test.
   - Respect every principle in the constitution (family-friendly, any device, accessible, private).
   - Do not invent decisions the idea does not imply: list them under "Open questions" as `[NEEDS CLARIFICATION: ...]`.
   - Keep `status: draft`.
4. Leave `plan.md` and `tasks.md` as generated; they are written after the spec is approved.
5. Reply with the spec path, a 3-line summary of the game, and the open questions.

Write the spec in English.
