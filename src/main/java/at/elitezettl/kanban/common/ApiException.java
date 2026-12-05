package at.elitezettl.kanban.common;

import java.util.Map;

/**
 * A failure that is reported to the client with the uniform error body. Thrown inside a transaction it rolls the
 * transaction back, so no {@code BoardChanged} event of that request reaches a client.
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final Map<String, String> fields;

    public ApiException(int status, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.fields = fields == null || fields.isEmpty() ? null : Map.copyOf(fields);
    }

    public static ApiException badRequest(String field, String message) {
        return new ApiException(400, "The request is invalid.", Map.of(field, message));
    }

    public static ApiException badRequest(Map<String, String> fields) {
        return new ApiException(400, "The request is invalid.", fields);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(403, message, null);
    }

    public static ApiException notFound(String message) {
        return new ApiException(404, message, null);
    }

    public static ApiException conflict(String message) {
        return new ApiException(409, message, null);
    }

    public static ApiException badGateway(String message) {
        return new ApiException(502, message, null);
    }

    public static ApiException unavailable(String message) {
        return new ApiException(503, message, null);
    }

    public int status() {
        return status;
    }

    public Map<String, String> fields() {
        return fields;
    }
}
