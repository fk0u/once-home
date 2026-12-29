#!/usr/bin/env bash
# Copies ONCE's data into one file, then opens that file again and checks it: a backup that cannot be read counts as failed.
# Runs every night as the user tahoe (once-backup.timer). Holds private data: keep the files to yourself.
set -euo pipefail
data=${TAHOE_DATA_DIR:-/var/lib/tahoe-server}; out=${ONCE_BACKUP_DIR:-/var/backups/once}; keep=${ONCE_BACKUP_KEEP:-14}
umask 077; mkdir -p "$out"; tmp=$(mktemp -d "$out/.work.XXXXXX"); trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/data"
# The database is copied by SQLite itself, so a write in the middle cannot tear it.
node --no-warnings -e 'const { DatabaseSync } = require("node:sqlite"); const d = new DatabaseSync(process.argv[1], { readOnly: true }); d.exec(`VACUUM INTO \x27${process.argv[2]}\x27`)' "$data/tahoe.db" "$tmp/data/tahoe.db"
# Everything else, without the live database files and the stream's throw-away segments.
tar cf - -C "$data" --exclude='./tahoe.db*' --exclude='./stream/live/*' --exclude='*.tmp' . | tar xf - -C "$tmp/data"
file="$out/once-$(date -u +%Y%m%d-%H%M%S).tgz"
tar czf "$tmp/new.tgz" -C "$tmp/data" .
mkdir "$tmp/check"; tar xzf "$tmp/new.tgz" -C "$tmp/check"
node --no-warnings -e '
  const { DatabaseSync } = require("node:sqlite"); const d = new DatabaseSync(process.argv[1], { readOnly: true });
  if (d.prepare("pragma integrity_check").get().integrity_check !== "ok") { console.error("The copy is damaged"); process.exit(1) }
  console.log("devices:", d.prepare("select count(*) c from devices").get().c)' "$tmp/check/tahoe.db"
mv "$tmp/new.tgz" "$file"
ls -1t "$out"/once-*.tgz | tail -n +$((keep + 1)) | while read -r old; do rm -f "$old"; done
echo "Backup checked: $file ($(du -h "$file" | cut -f1))"
