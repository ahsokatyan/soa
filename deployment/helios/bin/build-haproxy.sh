#!/bin/sh
set -eu
root=$1
case "$(uname -s)" in
    FreeBSD) target=freebsd ;;
    Linux) target=linux-glibc ;;
    *) printf '%s\n' 'Set HAPROXY_BIN to an OpenSSL-enabled HAProxy executable.' >&2; exit 1 ;;
esac
build=$(mktemp -d "${TMPDIR:-/tmp}/soa-haproxy.XXXXXXXX")
trap 'rm -rf "$build"' 0
trap 'exit 1' HUP INT TERM
mkdir -p "$root/runtime/logs"
log=$root/runtime/logs/haproxy-build.log
printf 'Building HAProxy. Log: %s\n' "$log"
if ! (
    cd "$build"
    if command -v gmake >/dev/null 2>&1; then
        gnu_make=$(command -v gmake)
    elif make --version 2>/dev/null | grep -q 'GNU Make'; then
        gnu_make=$(command -v make)
    else
        tar -xzf "$root/distributions/make-4.4.1.tar.gz"
        (cd make-4.4.1 && ./configure --disable-nls && sh build.sh)
        gnu_make=$build/make-4.4.1/make
    fi
    tar -xzf "$root/distributions/haproxy-3.2.28.tar.gz"
    cd haproxy-3.2.28
    "$gnu_make" -j2 TARGET="$target" USE_OPENSSL=1 USE_GETADDRINFO=1 DEBUG_CFLAGS=
    install -m 700 haproxy "$root/servers/haproxy"
) > "$log" 2>&1; then
    printf 'HAProxy build failed. See %s\n' "$log" >&2
    tail -n 16 "$log" >&2
    exit 1
fi
