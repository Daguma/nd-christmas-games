---
title: Constitution
sidebar_position: 1
---

# Project constitution

Non-negotiable principles. Every spec, plan and change must respect them; a plan that breaks one must say why and get explicit approval.

1. **Family first.** Games are playable by mixed ages (from about 6 years old) together, with short rules that fit on one screen and rounds under 10 minutes.
2. **Any device.** Every game works on phones (from 320px wide), tablets and desktops, with touch, mouse and keyboard. One shared device ("pass and play") is always supported.
3. **Accessible by default.** WCAG 2.2 AA: sufficient contrast, visible focus, labelled controls, nothing conveyed by color or sound alone, `prefers-reduced-motion` respected.
4. **Spec before code.** No minigame is implemented without an approved `spec.md` (what/why) and `plan.md` (how). Specs contain no implementation details.
5. **Test first.** Each acceptance criterion maps to at least one automated test written before the code that satisfies it.
6. **Safe and private.** No accounts, ads or personal data collection for playing. Camera or microphone use is optional and explained.
7. **Small, reviewable changes.** One task, one focused commit with its tests and docs.
