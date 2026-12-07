#!/bin/sh
. "$(dirname "$0")/common.sh"
case "$#:${1:-}" in
    1:hr-1|1:hr-2)
        tool balance "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT" "$1"
        tool status "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
        ;;
    0:)
        tool balance "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
        tool status "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
        tool smoke "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
        ;;
    *) printf '%s\n' 'Usage: sh bin/check.sh [remaining-hr]' >&2; exit 2 ;;
esac
