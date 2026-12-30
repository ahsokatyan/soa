#!/bin/sh
. "$(dirname "$0")/common.sh"
case "$#:${1:-}" in
    1:hr-1|1:hr-2) tool stop-process "$LAB_ROOT" "$1"; exit ;;
    0:) ;;
    *) printf '%s\n' 'Usage: sh bin/stop.sh [hr-1|hr-2]' >&2; exit 2 ;;
esac
result=0
for service in haproxy hr-2 hr-1 mule; do
    tool stop-process "$LAB_ROOT" "$service" || result=1
done
if [ -f "$DOMAIN_DIR/config/domain.xml" ]; then
    admin stop-domain --domaindir "$LAB_ROOT/runtime/payara-domains" soa || result=1
fi
tool stop-process "$LAB_ROOT" consul || result=1
exit "$result"
