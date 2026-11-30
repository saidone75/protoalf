# Alfresco SDK adapter

`unrest-sdk-adapter` targets **Alfresco Java SDK 7.3.3**, using its original `org.alfresco.core.handler.NodesApi` / `NodesApiClient` interfaces, DTOs and Spring `ResponseEntity` results. Java 17+ is required. Other SDK 7.x releases are not yet certified; keep the application's SDK starter version aligned with 7.3.3.

This is an initial, partial implementation. **Unsupported operations and options return Feign exceptions with status 501 and a JSON error envelope. There is no REST fallback.** Matching interface signatures does not yet imply complete REST semantic parity.

| SDK operation | Implemented subset |
|---|---|
| `getNode` | Explicit non-empty `fields` containing only `id` and/or `name`; no `include` or `relativePath` |
| `listNodeChildren` | Explicit `id`/`name` selection, pagination, exact totals, ascending name order; no filters, extra includes, relative path or source expansion |
| `deleteNode` | Non-permanent deletion (`permanent=null` or `false`), returning 204 |
| Other NodesApi operations | 501 before repository work |
| Other SDK API clients in opt-in Spring mode | 501, without calling the original Feign target |

An absent or empty fields list means a full REST response, which is **not implemented yet** and returns 501. Properties, custom node metadata, ACLs, content resources and mutations beyond standard deletion remain follow-up work. Unknown/unsupported field selections also return 501. Blank/invalid node IDs and invalid pagination on the implemented operations return 400. Pagination defaults are skipCount=0 and maxItems=100, with page sizes 1..1000; unknown totals are omitted rather than invented.

Listing RPCs select only the required backend fields. Single-node reads currently fetch the complete gRPC snapshot before projecting the SDK DTO; reducing that backend work is still outstanding. DTO projection uses the original SDK classes and their default values, as checked against SDK JSON deserialization. No upload/download streaming behavior has been emulated with whole-file buffering.

## Existing SDK Spring Boot application

Add `org.saidone:unrest-sdk-adapter:1.0-SNAPSHOT` alongside the existing `alfresco-acs-java-rest-api-spring-boot-starter:7.3.3`. Provide shared `NodeServiceClient` and `FileFolderServiceClient` beans from `org.saidone.unrest.client`, configured with the desired gRPC channel, shared ticket provider and deadlines. Their credentials determine the caller identity; Feign OAuth2/basic/delegated authentication is not automatically converted into gRPC tickets.

Enable replacement in `application.yml`:

```yaml
unrest:
  sdk:
    enabled: true
```

A complete runnable setup using the real SDK starter is available in [unrest-examples](../unrest-examples/README.md). Its `sdk` profile includes the shared client beans, YAML settings and original `NodesApi` calls; the default profile retains the direct gRPC example.

The auto-configuration replaces SDK `*ApiClient` bean products in place, preserving their Spring names, qualifiers and primary metadata. `NodesApi` and `NodesApiClient` injections therefore resolve the same gRPC adapter without registering a competing client. Other SDK API clients become explicit 501 clients until implemented. Missing required shared gRPC clients fail startup; they do not cause a REST fallback. In the default disabled mode, existing SDK beans are untouched.

Existing SDK calls use the same signatures:

```java
val response = nodesApi.getNode(nodeId, null, null, List.of("id", "name"));
val page = nodesApi.listNodeChildren(parentId, 0, 100, List.of("name ASC"),
        null, null, null, false, List.of("id", "name"));
```

For applications without the SDK starter, instantiate `new GrpcNodesApi(nodes, files)` directly or publish that object as a `NodesApiClient` bean. It borrows clients and channels; it never closes them.

## Errors and compatibility limits

Supported operations map common gRPC failures into the SDK's **default Feign exception hierarchy**, with a sanitized JSON body. Mappings include 400, 401, 403, 404, 409, 429, 501, 503 and 504. A failed deletion precondition maps to 409. The request stored in the exception has a synthetic `grpc://unrest/sdk/...` URL; it is not an HTTP request and contains no credentials. Server exception descriptions are not copied to the response. Custom Feign `ErrorDecoder`, retry policies and HTTP response headers/conditional requests are not reproduced.

Contract tests use original SDK types, in-process gRPC services and Spring contexts, including FactoryBean products. They cover supported projections/pagination/deletion, preflight rejection of unsupported options, all remaining NodesApi methods returning 501, error mapping, opt-in/disabled wiring and absence of REST delegation. Live Alfresco comparisons and a matrix of SDK minor versions remain outstanding. No benchmark was run for this implementation.

## UnRest naming

Java packages, including generated API classes, now use `org.saidone.unrest`; the shared source contract is `proto/unrest/v1/alfresco.proto`. Existing Java consumers must update imports and rebuild. The wire namespace `protoalf.v1`, server configuration keys `protoalf.*`, `PROTOALF_*` environment options, previous Alfresco module alias, Compose project identity and benchmark fixture seeds remain legacy compatibility identifiers. Changing them blindly would break existing connections, configuration, persisted volumes or baseline fingerprints. They are not names used for new modules or adapter classes.
