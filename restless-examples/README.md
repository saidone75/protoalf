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

# restless-alfresco examples

Read-only Spring Boot CLI examples. Both profiles share one gRPC channel, ticket provider and deadline configuration; the context closes the channel after the example finishes.

- Default: shared Java clients list Company Home children and search recently modified documents.
- `sdk`: the real Alfresco SDK 7.x starter supplies `NodesApi`, which the restless-alfresco adapter replaces. The example reads a node and its first ten children using original SDK signatures and DTOs, selecting only `id` and `name`.

## Run the SDK example

Build the executable JAR from the repository root:

```bash
mvn -pl restless-examples -am package
```

With the normal TLS Docker stack already running, export its CA:

```bash
docker compose -f docker/docker-compose.yml exec -T acs cat /grpc-certs/ca.crt > /tmp/restless-ca.crt
```

Run the SDK profile:

```bash
java -jar restless-examples/target/restless-examples.jar \
  --spring.profiles.active=sdk \
  --alfresco.trust-certificate=/tmp/restless-ca.crt
```

The starting node defaults to Company Home. Set `--example.node-ref=<node-id>` to list another folder. Run without the `sdk` profile for the direct-client example. An explicitly configured plaintext listener can be used with `--alfresco.trust-certificate=`; this does not change the server transport configuration.

## Configuration

Shared values are in `src/main/resources/application.yml`:

```yaml
alfresco:
  host: localhost
  port: 9090
  trust-certificate: ca.crt
  authority-override: ""
  deadline: 30s
  username: mcp
  password: example
```

Use environment variables such as `ALFRESCO_HOST`, `ALFRESCO_PORT`, `ALFRESCO_TRUST_CERTIFICATE`, `ALFRESCO_USERNAME` and `ALFRESCO_PASSWORD`, or Spring command-line properties. Use the credentials configured for the repository's MCP user when its password differs from the development default.

The `sdk` profile additionally loads `application-sdk.yml`, which enables `restless.sdk.enabled=true` and configures the original starter's `content.service.url`. In adapter mode those REST targets are not invoked. To run the same SDK example over REST, override `--restless.sdk.enabled=false` and provide a reachable `--content.service.url`; shared gRPC settings are still bound, so the configured CA must exist or be explicitly blank.

`GrpcClientConfiguration` creates the shared clients, `SdkExampleConfiguration` imports the original SDK configuration for the profile, and `SdkExample` demonstrates injection of `NodesApi`. Default execution excludes SDK registration and runs `GrpcExample` instead. Spring Boot in this module is aligned to the SDK's 4.0.6 runtime; the MCP application's version is independent.

The adapter is partial: full/default SDK snapshots and unsupported options return 501. See [coverage](../doc/SDK-ADAPTER.md). The example does not delete or mutate nodes. Tests start both application profiles against a local fake gRPC service, verify actual SDK bean replacement and channel shutdown, and require no live ACS or Docker environment.
