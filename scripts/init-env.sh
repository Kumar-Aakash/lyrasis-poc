#!/usr/bin/env bash
# Writes .env with random, local-only secrets. Never overwrites an existing .env.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -f .env ]; then echo ".env already exists, leaving it alone"; exit 0; fi
rnd() { LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 20; }
cat > .env <<ENV
DSPACE_DB_PASSWORD=$(rnd)
DSPACE_ADMIN_EMAIL=admin@rao-demo.example
DSPACE_ADMIN_PASSWORD=$(rnd)
DSPACE_SERVICE_USER=aspace-service@rao-demo.example
DSPACE_SERVICE_PASSWORD=$(rnd)
ASPACE_DB_ROOT_PASSWORD=$(rnd)
ASPACE_DB_PASSWORD=$(rnd)
ASPACE_ADMIN_USER=admin
ASPACE_ADMIN_PASSWORD=admin
ENV
chmod 600 .env
echo "Wrote .env (random local passwords). Keep it out of git."
