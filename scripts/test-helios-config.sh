#!/bin/sh
set -eu
repo=$(pwd)
pgbin=${1:-/usr/lib/postgresql/14/bin}
consul=$(command -v "${2:-consul}") || {
    printf '%s\n' 'Set the path to a Linux Consul binary.' >&2
    exit 1
}
JAVA_HOME=${3:-${JAVA_HOME:-}}
if [ -z "$JAVA_HOME" ]; then
    jdk=$(command -v java) || {
        printf '%s\n' 'Set JAVA_HOME to a Linux JDK.' >&2
        exit 1
    }
    JAVA_HOME=$(dirname "$(dirname "$(readlink -f "$jdk")")")
fi
export JAVA_HOME
if [ ! -x "$consul" ] || [ ! -x "$JAVA_HOME/bin/jar" ] || [ ! -x "$pgbin/initdb" ]; then
    printf '%s\n' 'A Linux JDK, Consul and PostgreSQL are required for local verification.' >&2
    exit 1
fi

fixture=$(mktemp -d /tmp/soa3-test.XXXXXXXX)
stage=$fixture/soa4-soap2-helios
pgport=15453
db_started=false
app_started=false
cleanup() {
    result=$?
    if "$app_started"; then
        cd "$stage"
        sh bin/stop.sh || result=1
    fi
    if "$db_started"; then
        "$pgbin/pg_ctl" -D "$fixture/pgdata" -w stop -m fast || result=1
    fi
    if [ "$result" -eq 0 ]; then
        cd "$repo"
        rm -rf "$fixture"
    else
        printf 'Validation files and logs: %s\n' "$fixture" >&2
    fi
    exit "$result"
}
trap cleanup 0
trap 'exit 1' HUP INT TERM

tar -xzf "$repo/dist/soa4-soap2-helios.tar.gz" -C "$fixture"
cp "$repo/dist/mule-standalone-4.12.0.tar.gz" "$stage/distributions/"
"$pgbin/initdb" -D "$fixture/pgdata" --auth-local=trust --auth-host=scram-sha-256 -U soa_local_admin --encoding=UTF8 --no-locale
"$pgbin/pg_ctl" -D "$fixture/pgdata" -l "$fixture/postgres.log" -o "-h 127.0.0.1 -p $pgport -k $fixture" -w start
db_started=true
"$pgbin/psql" -h "$fixture" -p "$pgport" -U soa_local_admin -d postgres -v ON_ERROR_STOP=1 <<'SQL'
CREATE ROLE s367056 LOGIN PASSWORD 'soa3-local-password';
CREATE DATABASE studs OWNER s367056;
SQL

umask 077
previous=$fixture/previous
mkdir -p "$previous/runtime/secrets" "$previous/runtime/certs" "$previous/servers/consul"
ln -s "$consul" "$previous/servers/consul/consul"
payara="$stage/distributions/payara-6.2025.11.zip"
if [ ! -r "$payara" ]; then payara="$repo/.runtime/downloads/payara-6.2025.11.zip"; fi
(cd "$previous/servers" && "$JAVA_HOME/bin/jar" xf "$payara")
if [ -n "${HAPROXY_BIN:-}" ]; then
    ln -s "$HAPROXY_BIN" "$previous/servers/haproxy"
    unset HAPROXY_BIN
fi
printf 'soa3-local-password\n' > "$previous/runtime/secrets/db-password"
printf 'soa3-local-store-password\n' > "$previous/runtime/secrets/store-password"
printf 'soa3-local-internal-token\n' > "$previous/runtime/secrets/internal-token"
SOA_TEST_STORE_PASSWORD=soa3-local-store-password "$JAVA_HOME/bin/keytool" -genkeypair -alias soa \
    -keyalg RSA -keysize 2048 -validity 1 -dname CN=localhost -ext SAN=dns:localhost \
    -storetype PKCS12 -storepass:env SOA_TEST_STORE_PASSWORD -noprompt \
    -keystore "$previous/runtime/certs/servers.p12"
cd "$stage"
sed -e 's/^PUBLIC_HOST=.*/PUBLIC_HOST=localhost/' -e 's/^PUBLIC_BIND=.*/PUBLIC_BIND=127.0.0.1/' \
    -e 's/^PORT_OFFSET=.*/PORT_OFFSET=13467/' \
    -e "s|127.0.0.1:5432/studs|127.0.0.1:$pgport/studs|" config/helios.conf > "$fixture/helios.conf"
cp "$fixture/helios.conf" config/helios.conf
sh bin/setup.sh "$previous"
for secret in db-password store-password internal-token; do
    cmp "$previous/runtime/secrets/$secret" "runtime/secrets/$secret"
done
cmp "$previous/runtime/certs/servers.p12" runtime/certs/servers.p12
test -L servers/payara6
test -L servers/consul
sh bin/start.sh
app_started=true
sh bin/check.sh
sh bin/stop.sh hr-1
sh bin/check.sh hr-2
sh bin/start.sh hr-1
sh bin/status.sh
sh bin/stop.sh hr-2
sh bin/check.sh hr-1
sh bin/start.sh hr-2
sh bin/status.sh
sh bin/stop.sh
app_started=false
test ! -e runtime/mule.pid
sh bin/start.sh
app_started=true
sh bin/check.sh
