#!/bin/sh
set -eu
root=$1
mule_home=$2
version=4.12.0
bootstrap="lib/boot/mule-module-reboot-$version.jar"
if [ -f "$mule_home/$bootstrap" ]; then
    exit 0
fi

archive="$root/distributions/mule-standalone-$version.tar.gz"
if [ ! -r "$archive" ]; then
    printf 'Copy mule-standalone-%s.tar.gz to %s/distributions and rerun setup.\n' "$version" "$root" >&2
    exit 1
fi
expected=$(cat "$root/config/mule.sha256")
if command -v sha256 >/dev/null 2>&1; then
    actual=$(sha256 -q "$archive")
else
    actual=$(sha256sum "$archive")
    actual=${actual%% *}
fi
if [ "$actual" != "$expected" ]; then
    printf 'Checksum mismatch: %s\n' "$archive" >&2
    exit 1
fi

staging=$(mktemp -d "$root/servers/.mule.XXXXXXXX")
trap 'rm -rf "$staging"' 0
trap 'exit 1' HUP INT TERM
tar -xzf "$archive" -C "$staging"
test -f "$staging/mule-standalone-$version/$bootstrap"
if [ -e "$mule_home" ]; then
    printf 'Existing Mule directory is incomplete: %s\n' "$mule_home" >&2
    exit 1
fi
mv "$staging/mule-standalone-$version" "$mule_home"
printf 'Mule Kernel %s installed.\n' "$version"
