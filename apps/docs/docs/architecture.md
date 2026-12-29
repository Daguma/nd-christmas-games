---
title: Architecture
sidebar_position: 3
---

# Architecture

The repository is an [Nx](https://nx.dev) monorepo. Nx runs and caches the `build`, `test`, `lint` and `serve` targets of every project, including the Maven-based API.

```text
apps/
├── web/     Angular 22 – responsive, accessible UI
├── api/     Spring Boot 4.2 on Java 25 (Maven wrapper)
└── docs/    Docusaurus – this site
specs/       Spec-Driven Development: constitution, templates, minigame specs
tools/
└── spec-cli/  `npm run spec:new` scaffolding command
```

## Web (`apps/web`)

- Standalone components, signals and OnPush change detection.
- App shell with skip link and `header`/`main`/`footer` landmarks; light and dark themes; respects reduced motion.
- Styling with [Tailwind CSS](https://tailwindcss.com) v4 utilities; theme tokens live in `apps/web/src/styles.css` and PostCSS is configured in `apps/web/.postcssrc.json`.
- Mobile-first CSS grid that adapts from phones to desktops.
- In development, `/api` is proxied to `http://localhost:8080` (`apps/web/proxy.conf.json`), passing the client's address in `X-Forwarded-For`. `npx nx serve web --configuration=lan` serves it to the home network.

## API (`apps/api`)

- `GET /api/games` returns the minigame catalog (`GameSummary`: `id`, `slug`, `title`, `minPlayers`, `maxPlayers`, which is `null` when a game has no maximum).
- `GET /actuator/health` for health checks.

## Minigame identity

Every minigame has a spec id `MG-NNN` and a slug, shared by its spec folder (`specs/minigames/NNN-slug`), its API catalog entry and its web route (`/games/<slug>`).
