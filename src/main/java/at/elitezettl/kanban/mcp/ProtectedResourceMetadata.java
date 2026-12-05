package at.elitezettl.kanban.mcp;

import java.util.List;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import at.elitezettl.kanban.access.Access;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * OAuth protected resource metadata (RFC 9728) of {@code /mcp}, which tells an MCP client where to sign its user in.
 * quarkus-oidc points the {@code 401} to {@code /.well-known/oauth-protected-resource/mcp}; this serves the document
 * there and, for clients that look only at the root, under {@code /.well-known/oauth-protected-resource}. It takes
 * the place of the document handler of quarkus-oidc, which needs {@code quarkus.oidc.auth-server-url} even when an
 * authorization server is configured (tests have none) and sends no content type. In open mode nothing is served
 * (both paths answer {@code 404}), so MCP clients connect without an OAuth step.
 */
@ApplicationScoped
public class ProtectedResourceMetadata {

    static final String ROOT_PATH = "/.well-known/oauth-protected-resource";
    static final String MCP_PATH = ROOT_PATH + "/mcp";

    @Inject
    Access access;

    @ConfigProperty(name = "quarkus.oidc.resource-metadata.resource")
    String resource;

    @ConfigProperty(name = "quarkus.oidc.resource-metadata.authorization-server")
    String authorizationServer;

    @ConfigProperty(name = "quarkus.oidc.resource-metadata.scopes")
    List<String> scopes;

    void register(@Observes Router router) {
        if (access.isOpen()) {
            return;
        }
        String document = new JsonObject()
                .put("resource", resource)
                .put("authorization_servers", new JsonArray().add(authorizationServer))
                .put("scopes_supported", new JsonArray(scopes))
                .put("bearer_methods_supported", new JsonArray().add("header"))
                .encode();
        for (String path : List.of(ROOT_PATH, MCP_PATH)) {
            router.get(path).order(Integer.MIN_VALUE).handler(context -> context.response()
                    .putHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                    .end(document));
        }
    }
}
