# Architecture Decision Records

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u)

[← Docs](../README.md)

An Architecture Decision Record (ADR) explains one design decision: the situation, the choice, and its cost.
Add a new file `NNNN-short-title.md` with the next number; never rewrite an accepted ADR, supersede it instead.

| ADR | Title | Status |
|---|---|---|
| [0001](0001-android-views-launcher.md) | The TV launcher uses Android Views, not Compose | Accepted |
| [0002](0002-shared-core-module.md) | Shared logic lives in a pure-JVM `:core` module | Accepted |
| [0003](0003-gpl-3-license.md) | License the project under GPL-3.0 | Accepted |
| [0004](0004-no-hosted-streams.md) | ONCE hosts no streams | Accepted |

Template:

```markdown
# NNNN. Title

- **Status:** Proposed | Accepted | Superseded by NNNN
- **Date:** YYYY-MM-DD
- **Owner:** @handle

## Context
## Decision
## Consequences
```
