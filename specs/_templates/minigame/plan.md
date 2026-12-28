---
spec_id: MG-__NUMBER__
sidebar_label: "Plan"
sidebar_position: 2
title: "__TITLE__ – technical plan"
status: draft
created: __DATE__
---

# MG-__NUMBER__: __TITLE__ – technical plan

<!--
SDD rule: write this plan only after spec.md has no open [NEEDS CLARIFICATION] items.
It describes HOW the spec is built, and must respect specs/constitution.md.
-->

## Spec reference

- Spec: [spec.md](./spec.md)

## Front-end (apps/web)

- Route: `/games/__SLUG__`
- Components: TODO
- State: TODO (signals, local only / synced with the API)

## Back-end (apps/api)

- Catalog entry: `GameSummary("MG-__NUMBER__", "__SLUG__", ...)`
- Endpoints: TODO (or "none, client-only game")
- Data: TODO

## Accessibility plan

- TODO: how each item in the spec's accessibility section is achieved and tested.

## Testing strategy

- Unit: TODO
- Integration / API: TODO
- Manual device check: phone, tablet, desktop.

## Risks and decisions

- TODO
