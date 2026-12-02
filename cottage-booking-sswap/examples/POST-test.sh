#!/usr/bin/env bash
set -euo pipefail

curl -i -X POST \
  http://localhost:8080/cottage-booking-sswap/CottageBookingService \
  -H 'Content-Type: text/turtle' \
  -H 'Accept: text/turtle' \
  --data-binary @cottage-booking-sswap/examples/RIG.ttl
