#!/bin/sh
. "$(dirname "$0")/common.sh"
tool verify "$LAB_ROOT"
if [ "$#" -gt 1 ]; then
    printf '%s\n' 'Usage: sh bin/setup.sh [previous-installation]' >&2
    exit 2
fi
if [ "$#" -eq 1 ]; then
    old_root=$(CDPATH= cd -P "$1" && pwd)
    if [ ! -f "$old_root/runtime/secrets/db-password" ]; then
        printf 'PostgreSQL password file missing in %s\n' "$old_root" >&2
        exit 1
    fi
    mkdir -p "$LAB_ROOT/runtime/secrets" "$LAB_ROOT/runtime/certs"
    for file in secrets/db-password secrets/internal-token secrets/store-password certs/servers.p12 certs/truststore.p12; do
        if [ -f "$old_root/runtime/$file" ] && [ ! -e "$LAB_ROOT/runtime/$file" ]; then
            install -m 600 "$old_root/runtime/$file" "$LAB_ROOT/runtime/$file"
        fi
    done
fi
if [ ! -f "$SOA_JDBC_PASSWORD_FILE" ]; then
    tool db-password "$LAB_ROOT"
fi
tool check-db "$LAB_ROOT"
mkdir -p "$LAB_ROOT/servers"
if [ ! -f "$PAYARA_DIR/glassfish/lib/client/appserver-cli.jar" ]; then
    case "$(uname -s)" in
        FreeBSD) tar -xf "$LAB_ROOT/distributions/payara-6.2025.11.zip" -C "$LAB_ROOT/servers" ;;
        *) (cd "$LAB_ROOT/servers" && "$JAVA_HOME/bin/jar" xf "$LAB_ROOT/distributions/payara-6.2025.11.zip") ;;
    esac
fi
if [ ! -x "$CONSUL_BIN" ]; then
    case "$(uname -s):$(uname -m)" in
        FreeBSD:amd64)
            mkdir -p "$LAB_ROOT/servers/consul"
            tar -xf "$LAB_ROOT/distributions/consul_2.1.1_freebsd_amd64.zip" -C "$LAB_ROOT/servers/consul"
            chmod u+x "$CONSUL_BIN"
            ;;
        *) printf '%s\n' 'Set CONSUL_BIN to the native Consul executable for this OS.' >&2; exit 1 ;;
    esac
fi
if [ ! -x "$HAPROXY_BIN" ]; then
    if [ "$HAPROXY_BIN" != "$LAB_ROOT/servers/haproxy" ]; then
        printf 'HAProxy binary is not executable: %s\n' "$HAPROXY_BIN" >&2
        exit 1
    fi
    sh "$LAB_ROOT/bin/build-haproxy.sh" "$LAB_ROOT"
fi
tool configure "$LAB_ROOT" "$WORKER_PORT" "$CLIENT_PORT" "$ADMIN_PORT" "$PORT_OFFSET"
"$CONSUL_BIN" validate "$LAB_ROOT/runtime/consul.d"
"$HAPROXY_BIN" -c -f "$LAB_ROOT/runtime/haproxy.cfg"
printf '%s\n' 'Setup complete. Next: sh bin/start.sh'
