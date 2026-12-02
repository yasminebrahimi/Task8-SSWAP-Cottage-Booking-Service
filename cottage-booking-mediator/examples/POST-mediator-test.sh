#!/usr/bin/env bash
set -euo pipefail

MEDIATOR_URL="${MEDIATOR_URL:-http://localhost:8080/cottage-booking-mediator/api/search}"
SSWAP_SERVICE_URL="${SSWAP_SERVICE_URL:-http://localhost:8080/cottage-booking-sswap/CottageBookingService}"

curl -i -X POST "$MEDIATOR_URL" \
  -H 'Content-Type: application/x-www-form-urlencoded; charset=UTF-8' \
  --data-urlencode "serviceUrl=$SSWAP_SERVICE_URL" \
  --data-urlencode 'bookerName=Yasmin Ebrahimi' \
  --data-urlencode 'requiredPlaces=4' \
  --data-urlencode 'requiredBedrooms=2' \
  --data-urlencode 'maxDistanceFromLake=50' \
  --data-urlencode 'requiredCity=Savonlinna' \
  --data-urlencode 'maxDistanceToCity=10' \
  --data-urlencode 'requiredDays=3' \
  --data-urlencode 'startingDay=15.12.2026' \
  --data-urlencode 'maxStartShift=1'
