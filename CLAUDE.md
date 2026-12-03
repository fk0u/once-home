# CLAUDE.md — Tahoe TV

Tahoe TV: calm glass-style Android TV launcher + free live TV, with companion apps
(Android phone, macOS, Windows, Debian/Ubuntu). Target device: Xiaomi Mi TV Stick
(Android 9, 1 GB RAM) — keep everything light.

Repo map: `launcher/` (Android TV app), `companion/`, `desktop/`, `core/`, `server/`,
`webos/`, `website/`, `data/` (channels), `tools/`, `docs/` (start with
`docs/ARCHITECTURE.md`), `agents/` (plans, tasks, handoffs).
Build: `./gradlew` (see `build-and-install.sh`, `docs/INSTALL.md`).

## Orchestration: Claude = orchestrator, Gemini (agy) = sub-agent

Claude owns the plan, the decisions, every file edit, and the final verification.
Gemini (via the `agy-delegate` plugin → `agy-bridge`) is a worker for bulk reading,
second opinions, and search. Gemini output is **advice, never truth**: verify
any claim (file:line, API, behaviour) before acting on it.

### When to delegate to Gemini
| Task | Command |
|---|---|
| Large multi-file / >300-line analysis | `agy-bridge --type analysis --digest --add-dir <dir> -- "<question>"` |
| Code question / debugging hypothesis | `agy-bridge --type code --digest --add-dir <dir> -- "<question>"` |
| Adversarial review of a diff or plan | `{ git diff main...HEAD; echo; echo "Critique critically:"; } \| agy-bridge --type review --digest` |
| Cited web research | `agy-bridge --type search --digest -- "<query>"` |
| Draft an implementation (Claude applies it) | `agy-bridge --type implement --digest --add-dir <dir> -- "<spec>"` |

Keep doing yourself (don't delegate): small reads/edits, anything touching
git/commits/PRs, final decisions, and verification (build, tests, running the app).

### Rules
- Prefer inline `agy-bridge` in Bash; use the `agy-delegate-code` /
  `agy-delegate-search` subagents only when context isolation is worth it.
- Pass `--add-dir` with the **narrowest** directory, not the repo root.
- Never send secrets: `secrets.example.properties`-style real files, keystores,
  `.env`, tokens, or user PII.
- Independent questions can run in parallel (background Bash).
- If agy fails or times out, continue the work yourself — don't block on it.
- Summarise Gemini's findings for the user; label them as coming from Gemini.

## Conventions
- Commit/PR attribution: see memory rule (bensoncloud co-author, not Claude).
- Health-check bot commits (`chore(health)… [skip ci]`) are automated; don't edit
  their output files by hand.
