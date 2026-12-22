#!/usr/bin/env bash
# Runs INSIDE the dspace container (mounted at /seed). Idempotent: skips if the community exists.
set -euo pipefail
: "${ADMIN_EMAIL:?}" "${ADMIN_PASSWORD:?}"
D=/dspace/bin/dspace
if ! $D user -L 2>/dev/null | grep -q "$ADMIN_EMAIL"; then
  $D create-administrator -e "$ADMIN_EMAIL" -f Demo -l Admin -p "$ADMIN_PASSWORD" -c en
fi
if [ -n "${SERVICE_EMAIL:-}" ] && ! $D user -L 2>/dev/null | grep -q "$SERVICE_EMAIL"; then
  $D user -a -m "$SERVICE_EMAIL" -g ArchivesSpace -s Service -p "$SERVICE_PASSWORD" -l en
fi
if [ -f /dspace/seed-done ]; then echo "DSpace content already seeded"; exit 0; fi
$D structure-builder -f /seed/structure.xml -o /tmp/structure-out.xml -e "$ADMIN_EMAIL"
cat /tmp/structure-out.xml
corr=$(grep -o 'identifier="[^"]*"' /tmp/structure-out.xml | sed -n 2p | cut -d'"' -f2)
phot=$(grep -o 'identifier="[^"]*"' /tmp/structure-out.xml | sed -n 3p | cut -d'"' -f2)
$D import --add --eperson="$ADMIN_EMAIL" --collection="$corr" --source=/seed/saf/correspondence --mapfile=/tmp/map-corr --disable_inheritance 2>&1 | tail -3 || \
  $D import --add --eperson="$ADMIN_EMAIL" --collection="$corr" --source=/seed/saf/correspondence --mapfile=/tmp/map-corr
$D import --add --eperson="$ADMIN_EMAIL" --collection="$phot" --source=/seed/saf/photographs --mapfile=/tmp/map-phot
$D index-discovery -b
touch /dspace/seed-done
echo "SEEDED community + collections: $corr $phot"
