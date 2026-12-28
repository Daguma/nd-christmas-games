---
title: Getting started
sidebar_position: 2
---

# Getting started

## Requirements

- Node.js 22+ and npm 10+
- JDK 25 with `JAVA_HOME` set (Maven comes with `apps/api/mvnw`)

## Run locally

```bash
npm install
npm run api      # Spring Boot API on http://localhost:8080
npm start        # Angular app on http://localhost:4200, proxies /api to the API
npm run docs     # this site on http://localhost:3000
```

To play from phones on the home network, see [Christmas Song Bingo](./song-bingo.md#run-it-on-the-home-network-windows).

## Checks

```bash
npm test         # every project's tests through Nx
npm run build
npm run lint
```

Run a single project with `npx nx <target> <project>`, for example `npx nx test api`.

## Create a minigame spec

```bash
npm run spec:new -- "Guess the Christmas carol someone is humming"
```

Options: `--title "<title>"` and `--slug <slug>`. See the [SDD workflow](/specs).
