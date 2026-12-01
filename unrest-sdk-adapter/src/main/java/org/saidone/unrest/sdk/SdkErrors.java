package org.saidone.unrest.sdk;

import feign.FeignException;
import feign.Request;
import feign.Response;
import io.grpc.StatusRuntimeException;
import lombok.val;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Maps transport status to the SDK's default Feign exception hierarchy without exposing server details. */
final class SdkErrors {

    private SdkErrors() {
    }

    static FeignException notImplemented(String operation) {
        return error(operation, 501, "Operation or options not implemented by UnRest");
    }

    static FeignException invalid(String operation) {
        return error(operation, 400, "Invalid request parameters");
    }

    static FeignException rangeNotSatisfiable(String operation, String contentRange) {
        return error(operation, 416, "Requested byte range is not satisfiable", contentRange);
    }

    static FeignException from(String operation, StatusRuntimeException failure) {
        val status = switch (failure.getStatus().getCode()) {
            case INVALID_ARGUMENT, OUT_OF_RANGE -> 400;
            case UNAUTHENTICATED -> 401;
            case PERMISSION_DENIED -> 403;
            case NOT_FOUND -> 404;
            case ALREADY_EXISTS, ABORTED -> 409;
            case FAILED_PRECONDITION -> operation.equals("NodesApi#deleteNode") ? 409 : 412;
            case RESOURCE_EXHAUSTED -> 429;
            case UNIMPLEMENTED -> 501;
            case UNAVAILABLE -> 503;
            case DEADLINE_EXCEEDED -> 504;
            default -> 500;
        };
        return error(operation, status, "UnRest repository call failed");
    }

    private static FeignException error(String operation, int status, String summary) {
        return error(operation, status, summary, null);
    }

    private static FeignException error(String operation, int status, String summary, String contentRange) {
        val headers = contentRange == null ? Map.<String, Collection<String>>of("Content-Type", List.of("application/json"))
                : Map.<String, Collection<String>>of("Content-Type", List.of("application/json"), "Content-Range", List.of(contentRange));
        val name = operation.substring(operation.lastIndexOf('#') + 1);
        val method = name.startsWith("get") || name.startsWith("list") ? Request.HttpMethod.GET
                : name.startsWith("delete") ? Request.HttpMethod.DELETE
                : name.startsWith("update") ? Request.HttpMethod.PUT : Request.HttpMethod.POST;
        val request = Request.create(method, "grpc://unrest/sdk/" + operation.replace('#', '/'),
                Map.of(), new byte[0], StandardCharsets.UTF_8, null);
        val body = "{\"error\":{\"statusCode\":" + status + ",\"briefSummary\":\"" + summary + "\"}}";
        return FeignException.errorStatus(operation, Response.builder().request(request).status(status)
                .reason(summary).headers(headers)
                .body(body, StandardCharsets.UTF_8).build());
    }
}
