package at.elitezettl.kanban.common;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Body of every 4xx (except 401) and 503 answer under {@code /api}.
 *
 * @param status  the HTTP status
 * @param message a human-readable English sentence
 * @param fields  for validation errors: field name to message; absent otherwise
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorBody(int status, String message, Map<String, String> fields) {
}
