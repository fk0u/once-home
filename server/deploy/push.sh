#!/usr/bin/env bash
# From your own computer: sends the ONCE server and the built website to a server and runs setup.sh there. Also how to update.
#   (cd website && npm ci && npm run build)
#   bash server/deploy/push.sh ubuntu@203.0.113.7 --domain once.example --email you@example
set -euo pipefail
cd "$(dirname "$0")/../.."
host=${1:?ubuntu@address of the server?}; shift
[ -f website/out/index.html ] || { echo "Build the website first: (cd website && npm ci && npm run build)" >&2; exit 1; }
args=$(printf '%q ' "$@")
COPYFILE_DISABLE=1 tar czf - server/src server/assets server/deploy server/package.json website/out |
  ssh "$host" "d=\$(mktemp -d) && tar xzf - -C \"\$d\" && sudo bash \"\$d/server/deploy/setup.sh\" $args; s=\$?; rm -rf \"\$d\"; exit \$s"
