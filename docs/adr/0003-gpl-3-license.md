# 0003. License the project under GPL-3.0

- **Status:** Accepted (supersedes the earlier MIT license)
- **Date:** 2026-12-04
- **Owner:** [@fk0u](https://github.com/fk0u)

## Context

ONCE was MIT-licensed. MIT lets anyone take the code, close it, and sell it as their own product without sharing
changes. The owner wants ONCE to stay open for everyone who receives it.

## Decision

Relicense the project under the GNU General Public License v3.0 ([#233](https://github.com/fk0u/once-home/pull/233)).
Third-party code and assets keep their own licenses. `THIRD_PARTY_NOTICES.md` lists them;
[TODO: complete that inventory].

## Consequences

- Anyone who distributes ONCE or a modified version must provide the source under GPL-3.0.
- Selling ONCE is still allowed by the license, but buyers get the same freedoms and the source.
- Contributions are accepted under GPL-3.0 (see `CONTRIBUTING.md`).
- Versions released before the change remain available under MIT.
