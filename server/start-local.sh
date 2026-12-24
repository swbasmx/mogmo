#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ ! -f certs/dev-cert.pem || ! -f certs/dev-key.pem ]]; then
  ./generate-dev-cert.sh
fi
if [[ -f .env ]]; then
  exec node --env-file=.env server.mjs
else
  DEV_MODE=1 node server.mjs
fi
