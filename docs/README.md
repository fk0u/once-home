# ONCE documentation

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u)

[← Project README](../README.md)

Find your role below, then open the first document in that row.

## By reader

| I am… | Start with | Then |
|---|---|---|
| A viewer or family member | [User guide](USER-GUIDE.md) | [Install guide](INSTALL.md) |
| Setting up a TV for someone | [Install guide](INSTALL.md) · [Bahasa Indonesia](id/INSTALL.md) | [User guide](USER-GUIDE.md#kids-profile) |
| A new contributor | [CONTRIBUTING.md](../CONTRIBUTING.md) | [Architecture](ARCHITECTURE.md) |
| A translator | [Translating guide](TRANSLATING.md) | [CONTRIBUTING.md](../CONTRIBUTING.md#translations) |
| Running the website or server | [Admin and API](ADMIN.md) | [Deploy runbook](runbooks/DEPLOY.md) |
| Cutting a release | [Release runbook](runbooks/RELEASE.md) | [CHANGELOG.md](../CHANGELOG.md) |

## Main documents

Reference material also lives here: [brand/](brand/) (logo and brand rules), [design/](design/) and
[screenshots/](screenshots/README.md). [diary/](diary/) holds working notes.

### Using ONCE

| Document | What it covers |
|---|---|
| [USER-GUIDE.md](USER-GUIDE.md) | Every screen, remote key and setting on the TV, phone and desktop |
| [INSTALL.md](INSTALL.md) · [id/INSTALL.md](id/INSTALL.md) | Installing on each device, permissions, API keys, debloat, restoring the TV |
| [ACCOUNTS.md](ACCOUNTS.md) | The optional private account server that syncs a profile between phone and TV |
| [CONTRIBUTING.md](../CONTRIBUTING.md) · [id/CONTRIBUTING.md](id/CONTRIBUTING.md) | How to contribute |

### Engineering

| Document | What it covers |
|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | Modules, the live TV pipeline, phone ↔ TV link, control plane, build and CI |
| [HOSPITALITY.md](HOSPITALITY.md) | ONCE+ Hospitality variant: guest home, install-on-tap apps, device-owner provisioning |
| [adr/](adr/) | Architecture Decision Records (ADRs): why the project is built the way it is |
| [ADMIN.md](ADMIN.md) | Website pages, admin dashboard, control plane HTTP API, privacy |
| [SOURCES.md](SOURCES.md) | Channel sources, filtering rules, 7-day takedown policy |
| [DEVICES.md](DEVICES.md) | TVs, boxes and sticks ONCE knows, their remotes, and how to add one |
| [THEMES.md](THEMES.md) | Making your own TV theme: ready-made, in the browser or in CSS |
| [TRANSLATING.md](TRANSLATING.md) | Adding or improving an app language |

### Operations

| Document | What it covers |
|---|---|
| [runbooks/DEPLOY.md](runbooks/DEPLOY.md) | Deploying the website and the control plane, with rollback |
| [runbooks/RELEASE.md](runbooks/RELEASE.md) | Tagging a release, building artifacts, blocking old versions |

### Plans

| Document | What it covers |
|---|---|
| [ROADMAP.md](ROADMAP.md) · [id/ROADMAP.md](id/ROADMAP.md) | Long-term direction |
| [ROADMAP-4.1.md](ROADMAP-4.1.md) | The proposed 4.1 release for 30 December 2026 (Indonesian) |
| [ROADMAP-2027.md](ROADMAP-2027.md) | The proposed big update for 2027, ONCE 5.0 (Indonesian) |
| [ROADMAP-4.0.2.md](ROADMAP-4.0.2.md) | The next fix release |
| [ROADMAP-BACKEND-4.0.7.md](ROADMAP-BACKEND-4.0.7.md) | Backend hardening and optimisation for 4.0.7 (device tokens, backups, caching, channel reliability) |
| [archive/](archive/) | Old plans and handoffs, kept for history. Don't rely on them |

## Writing rules for these docs

- Active voice, present tense, one idea per paragraph.
- Numbered lists for steps, bullet lists for everything else.
- New and rewritten documents start with **Last updated** and **Owner**. Older documents get them when next revised.
- Unknown facts are marked `[TODO: …]`, never guessed.
- Screenshots come from the real app with real data. Crop or blur faces and personal names.
