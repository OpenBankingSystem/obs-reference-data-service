#!/usr/bin/env bash
set -euo pipefail
reference_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ "$(uname -s)" == "Darwin" ]]; then
  export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE="${TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE:-/var/run/docker.sock}"
  if [[ -z "${DOCKER_HOST:-}" ]]; then
    export DOCKER_HOST="$(docker context inspect --format '{{.Endpoints.docker.Host}}')"
  fi
fi
mvn -B -ntp -f "$reference_root/../obs-tls/pom.xml" install -DskipTests
mvn -B -ntp -f "$reference_root/../obs-audit-service/pom.xml" -pl api -am install -DskipTests
mvn -B -ntp -f "$reference_root/../obs-messaging-contract/pom.xml" install -DskipTests
mvn -B -ntp -f "$reference_root/../obs-messaging/pom.xml" install -DskipTests
mvn -B -ntp -f "$reference_root/../obs-nbu-adapter/pom.xml" -pl api -am install -DskipTests
mvn -B -ntp -f "$reference_root/pom.xml" verify
