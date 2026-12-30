#!/bin/sh
set -eu

: "${MULE_HOME:?Set MULE_HOME to the Mule Kernel installation}"
: "${SOA_TRUSTSTORE:?Set SOA_TRUSTSTORE to the Worker PKCS12 truststore}"
: "${SOA_STORE_PASSWORD:?Set SOA_STORE_PASSWORD for that truststore}"

# Mule 4.12 resolves stores from the app classpath by default. Use Payara's generated store.
exec "$MULE_HOME/bin/mule" \
    -M-Dmule.tlsStores.filesystemLookup.enable=true \
    "-M-Dworker.bridge.port=${SOA_MULE_BRIDGE_PORT:-8501}" \
    "-M-Dworker.soap.host=${SOA_MULE_WORKER_HOST:-localhost}" \
    "-M-Dworker.soap.port=${SOA_MULE_WORKER_PORT:-8443}"
