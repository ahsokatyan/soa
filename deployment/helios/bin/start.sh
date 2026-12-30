#!/bin/sh
. "$(dirname "$0")/common.sh"
if [ ! -f "$DOMAIN_DIR/config/domain.xml" ] || [ ! -f "$LAB_ROOT/runtime/haproxy.cfg" ] || [ ! -d "$MULE_HOME/lib/boot" ]; then
    printf '%s\n' 'Run sh bin/setup.sh first.' >&2
    exit 1
fi
load_app_secrets
case "$#:${1:-}" in
    1:hr-1|1:hr-2)
        hr_launch "$1"
        if ! wait_hr "$1"; then tool stop-process "$LAB_ROOT" "$1"; exit 1; fi
        exit 0
        ;;
    0:) ;;
    *) printf '%s\n' 'Usage: sh bin/start.sh [hr-1|hr-2]' >&2; exit 2 ;;
esac

tool check-db "$LAB_ROOT"
tool ports "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT" "$ADMIN_PORT" "$PORT_OFFSET"
# Refresh the old generated deployment while the domain is stopped. Keep a
# recoverable backup to avoid Windows JAR locks during local validation too.
tool prepare-deploy "$LAB_ROOT"
started=''
payara_started=false
consul_started=false
cleanup() {
    result=$?
    if [ "$result" -ne 0 ]; then
        for service in $started; do tool stop-process "$LAB_ROOT" "$service" || true; done
        if "$payara_started"; then admin stop-domain --domaindir "$LAB_ROOT/runtime/payara-domains" soa || true; fi
        if "$consul_started"; then tool stop-process "$LAB_ROOT" consul || true; fi
    fi
}
trap cleanup 0
trap 'exit 1' HUP INT TERM

launch consul env GOMAXPROCS=2 "$CONSUL_BIN" agent "-config-dir=$LAB_ROOT/runtime/consul.d"
consul_started=true
tool wait-consul "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
payara_started=true
admin start-domain --domaindir "$LAB_ROOT/runtime/payara-domains" soa
admin deploy --force=true --name workers "$LAB_ROOT/apps/workers.ear"
tool wait-worker "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
mkdir -p "$MULE_HOME/apps"
install -m 600 "$LAB_ROOT/apps/mule-hr-bridge.jar" "$MULE_HOME/apps/mule-hr-bridge.jar"
launch mule sh "$LAB_ROOT/bin/run-mule.sh"
started="mule $started"
if ! tool wait-mule "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"; then
    printf 'Mule ESB did not become ready. Mule log: %s/runtime/logs/mule.out.log\n' "$LAB_ROOT" >&2
    exit 1
fi

hr_launch hr-1
started="hr-1 $started"
hr_launch hr-2
started="hr-2 $started"
wait_hr hr-1
wait_hr hr-2
launch haproxy "$HAPROXY_BIN" -db -f "$LAB_ROOT/runtime/haproxy.cfg"
started="haproxy $started"
tool wait-client "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
tool balance "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT"
printf 'Worker: %s/workers\n' "$SOA_PUBLIC_WORKER_URL"
printf 'HR WSDL: https://%s:%s/soap/hr?wsdl\n' "$PUBLIC_HOST" "$CLIENT_PORT"
printf 'Client: https://%s:%s/\n' "$PUBLIC_HOST" "$CLIENT_PORT"
printf 'Swagger: https://%s:%s/docs/index.html\n' "$PUBLIC_HOST" "$CLIENT_PORT"
