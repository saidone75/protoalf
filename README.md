<!--
restless-alfresco - Alfresco repository services over gRPC
Copyright (C) 2026 Saidone
SPDX-License-Identifier: GPL-3.0-only

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License, version 3,
as published by the Free Software Foundation.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program. If not, see <https://www.gnu.org/licenses/>.
-->

# restless-alfresco

[![CI](https://github.com/saidone75/restless-alfresco/actions/workflows/ci.yml/badge.svg)](https://github.com/saidone75/restless-alfresco/actions/workflows/ci.yml)
[![Javadoc](https://github.com/saidone75/restless-alfresco/actions/workflows/publish-javadoc.yml/badge.svg)](https://saidone75.github.io/restless-alfresco/javadoc/)

Alfresco repository services over **gRPC**, with a Java client and an **MCP server**.
Work in progress.

## Modules

- `restless-platform`: Alfresco 7 repository module exposing gRPC services aligned with Alfresco APIs.
- `restless-client`: one Java client per repository service, sharing ticket authentication and streaming support.
- `restless-sdk-adapter`: Alfresco SDK 7.x adapter for node operations, ticket lifecycle, person lookup, group memberships, search, versions and trashcan operations ([coverage and setup](doc/SDK-ADAPTER.md)).
- `restless-mcp`: Spring AI MCP server using the gRPC client.
- `restless-examples`: Spring Boot examples for direct gRPC and SDK usage ([run instructions](restless-examples/README.md)).

The shared contract is in [`proto/restless/v1/alfresco.proto`](proto/restless/v1/alfresco.proto).
API details are in the [Javadoc](https://saidone75.github.io/restless-alfresco/javadoc/).
Folder listings can skip exact totals; existing calls keep exact counting by default.
Listings and searches return name, type and properties by default; use a `*` field mask or `NodeServiceClient.getNode` for complete snapshots.

## Build and run

Requires **JDK 21**, **Maven** and **Docker Compose**.

```bash
mvn clean package             # Build and test all modules
./run-docker.sh build_start    # Build images and start the development stack
```

The stack includes Alfresco 7 with the platform module, Share, PostgreSQL, Solr, ActiveMQ,
content transforms and the MCP server. gRPC TLS certificates and the MCP user are created automatically.

| Service | Address |
|---|---|
| Alfresco | http://localhost:8080/alfresco |
| Share | http://localhost:8180/share |
| gRPC (TLS) | `localhost:9090` |
| MCP (Streamable HTTP) | http://localhost:8090/mcp |

Alfresco/Share: `admin` / `admin`. MCP repository user: `mcp` / `example`
(override with `MCP_ALFRESCO_PASSWORD`). The MCP endpoint has no authentication; this stack is for local development.

```bash
./run-docker.sh reload_acs     # Rebuild the platform JAR and ACS image, recreate ACS
./run-docker.sh reload_mcp     # Rebuild and recreate MCP
./run-docker.sh status
./run-docker.sh tail
./run-docker.sh stop           # Preserve data volumes
```

`./run-docker.sh --help` lists all commands. `purge` deletes the stack's data volumes.

To connect Claude Code:

```bash
claude mcp add --transport http alfresco http://localhost:8090/mcp
```

Performance regression runs: `./run-benchmark.bb` ([instructions](doc/BENCHMARK.md#automated-docker-regression-run)).
Content channels: configure `MCP_GRPC_CONTENT_CHANNELS` for Docker (default `1`, range `1..64`).
Platform logging defaults to `info`; set `PROTOALF_LOG_LEVEL=debug` to log each RPC.
Upload staging uses configurable memory/disk limits ([settings](doc/UPLOADS.md)).
