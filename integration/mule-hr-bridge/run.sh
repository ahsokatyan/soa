#!/bin/sh
set -eu

: "${MULE_HOME:?Set MULE_HOME to the Mule Kernel installation}"
: "${SOA_TRUSTSTORE:?Set SOA_TRUSTSTORE to the Worker PKCS12 truststore}"
: "${SOA_STORE_PASSWORD:?Set SOA_STORE_PASSWORD for that truststore}"

# Start the Kernel directly on Java 17. The distribution has no amd64 FreeBSD wrapper.
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
launcher_dir=$(CDPATH= cd -P "$(dirname "$0")" && pwd)
exec "$java" \
    "-Dmule.home=$MULE_HOME" "-Dmule.base=$MULE_HOME" \
    "-Dworker.bridge.port=${SOA_MULE_BRIDGE_PORT:-8501}" \
    "-Dworker.consul.port=${SOA_MULE_CONSUL_PORT:-8500}" \
    "-Dworker.service.name=${SOA_WORKER_SERVICE_NAME:-worker-service}" \
    --module-path "$MULE_HOME/lib/boot" \
    "@$launcher_dir/mule-jvm.args"
