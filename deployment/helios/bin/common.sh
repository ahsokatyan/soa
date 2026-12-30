#!/bin/sh
# Sourced by the scripts in this bin directory; not a standalone command.
set -eu
umask 077
LAB_ROOT=$(CDPATH= cd -P "$(dirname "$0")/.." && pwd)
. "$LAB_ROOT/config/helios.conf"
# Helios supplies a 128 MB metaspace limit via _JAVA_OPTIONS. Remove it only
# in this script and its children; account-wide shell settings are untouched.
unset _JAVA_OPTIONS
if [ -z "$JAVA_HOME" ]; then
    JAVA_HOME=$(java -XshowSettings:properties -version 2>&1 | sed -n 's/^[[:space:]]*java.home = //p' | head -n 1)
fi
if [ ! -x "$JAVA_HOME/bin/java" ]; then
    printf '%s\n' 'Java not found. Set JAVA_HOME in config/helios.conf.' >&2
    exit 1
fi
export JAVA_HOME
JAVA="$JAVA_HOME/bin/java"
PAYARA_DIR="$LAB_ROOT/servers/payara6"
DOMAIN_DIR="$LAB_ROOT/runtime/payara-domains/soa"
CONSUL_BIN=${CONSUL_BIN:-"$LAB_ROOT/servers/consul/consul"}
HAPROXY_BIN=${HAPROXY_BIN:-"$LAB_ROOT/servers/haproxy"}
MULE_HOME="$LAB_ROOT/servers/mule-standalone-4.12.0"
cd "$LAB_ROOT"
export PUBLIC_HOST PUBLIC_BIND REDIRECT_PORT HR1_PORT HR2_PORT CONSUL_PORT MULE_BRIDGE_PORT
export SOA_PUBLIC_WORKER_URL SOA_PUBLIC_HR_URL SOA_CLIENT_ORIGINS SOA_ORGANIZATIONS
SOA_WORKER_URL="https://localhost:$WORKER_PORT/workers/api"
SOA_CONSUL_URL="http://127.0.0.1:$CONSUL_PORT"
SOA_MULE_WORKER_BRIDGE_URL="http://127.0.0.1:$MULE_BRIDGE_PORT/soap/worker"
SOA_MULE_BRIDGE_PORT=$MULE_BRIDGE_PORT
SOA_MULE_WORKER_PORT=$WORKER_PORT
SOA_JDBC_PASSWORD_FILE="$LAB_ROOT/runtime/secrets/db-password"
unset SOA_JDBC_PASSWORD
SOA_TRUSTSTORE="$LAB_ROOT/runtime/certs/truststore.p12"
export SOA_CONSUL_URL SOA_WORKER_URL SOA_JDBC_URL SOA_JDBC_USER SOA_JDBC_SCHEMA SOA_JDBC_PASSWORD_FILE SOA_JDBC_DRIVER SOA_TRUSTSTORE
export MULE_HOME SOA_MULE_WORKER_BRIDGE_URL SOA_MULE_BRIDGE_PORT SOA_MULE_WORKER_PORT
load_app_secrets() {
    SOA_INTERNAL_TOKEN=$(cat "$LAB_ROOT/runtime/secrets/internal-token")
    SOA_STORE_PASSWORD=$(cat "$LAB_ROOT/runtime/secrets/store-password")
    export SOA_INTERNAL_TOKEN SOA_STORE_PASSWORD
}
tool() {
    "$JAVA" -Xms16m -Xmx96m -XX:MaxMetaspaceSize=96m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC \
        -Djdk.httpclient.allowRestrictedHeaders=connection -cp "$LAB_ROOT/tools:$LAB_ROOT/tools/lib/*" DeployTool "$@"
}
admin() {
    "$JAVA" -Xms16m -Xmx96m -XX:MaxMetaspaceSize=96m \
        -Duser.home="$LAB_ROOT/runtime/admin-home" \
        -jar "$PAYARA_DIR/glassfish/lib/client/appserver-cli.jar" \
        --host 127.0.0.1 --port "$ADMIN_PORT" --interactive=false "$@"
}
launch() {
    service=$1
    shift
    pid_file="$LAB_ROOT/runtime/$service.pid"
    if [ -f "$pid_file" ]; then
        recorded=$(cat "$pid_file")
        case "$recorded" in
            ''|*[!0-9]*) printf 'Invalid PID file: %s\n' "$pid_file" >&2; return 1 ;;
        esac
        if [ "$recorded" -gt 1 ] && kill -0 "$recorded" 2>/dev/null; then
            printf 'Process already recorded for %s (PID %s)\n' "$service" "$recorded" >&2
            return 1
        fi
    fi
    nohup "$@" > "$LAB_ROOT/runtime/logs/$service.out.log" 2>&1 < /dev/null &
    printf '%s\n' "$!" > "$pid_file"
}
hr_launch() {
    instance=$1
    case "$instance" in
        hr-1) port=$HR1_PORT ;;
        hr-2) port=$HR2_PORT ;;
        *) printf 'Unknown HR instance: %s\n' "$instance" >&2; return 2 ;;
    esac
    launch "$instance" "$JAVA" -Xms32m -Xmx192m -XX:MaxMetaspaceSize=160m -XX:ActiveProcessorCount=2 \
        -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true "-Dsoa.hr.instance=$instance" \
        -jar "$LAB_ROOT/apps/hr-service.jar" "--server.port=$port" \
        "--server.ssl.key-store=file:$LAB_ROOT/runtime/certs/servers.p12" --server.ssl.key-alias=soa
}

wait_hr() {
    tool wait-hr "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT" "$1"
}
