#!/usr/bin/env bash
# restless-alfresco - Alfresco repository services over gRPC
# Copyright (C) 2026 Saidone
# SPDX-License-Identifier: GPL-3.0-only
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License, version 3,
# as published by the Free Software Foundation.
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License
# along with this program. If not, see <https://www.gnu.org/licenses/>.

set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../../../.."

# Test classes are not packaged into the client JAR and the benchmark is never run by Surefire.
mvn -q -pl restless-client -am test-compile
mvn -q -f restless-client/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.1.1:build-classpath \
    -DincludeScope=test -Dmdep.outputFile=target/benchmark-classpath.txt
BENCH_GIT_REVISION=$(git rev-parse HEAD)
export BENCH_GIT_REVISION
benchmark_classpath="restless-client/target/test-classes:restless-client/target/classes:$(cat restless-client/target/benchmark-classpath.txt)"
exec java -cp "$benchmark_classpath" org.saidone.restless.client.benchmark.RepositoryBenchmark "$@"
