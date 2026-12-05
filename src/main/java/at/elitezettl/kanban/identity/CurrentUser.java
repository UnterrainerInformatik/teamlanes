package at.elitezettl.kanban.identity;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.jwt.JsonWebToken;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.lane.PersonAccounts;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.CurrentVertxRequest;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

/**
 * The caller of the current request.
 * <p>
 * Keycloak mode: read from the access token: {@code preferred_username}, {@code name}, {@code email},
 * {@code realm_access.roles}, {@code resource_access.<client>.roles} and {@code exp}. A secondary account of a person
 * stands for the main account: user name, name and e-mail are then the main account's, the roles stay the token's.
 * <p>
 * Open mode: the active person lane named by the header {@value #PERSON_HEADER} (its main lane for a merged one),
 * without roles and token; without the header, or when it names no active person, the caller is anonymous. An
 * {@code Authorization} header is ignored. Every caller of open mode counts as administrator.
 */
@RequestScoped
public class CurrentUser {

    /** Header with which a request in open mode names the person it acts for. */
    public static final String PERSON_HEADER = "X-Kanban-Person";

    /** Client role that makes the caller an administrator. */
    public static final String ADMIN_ROLE = "admin";

    /** The person named by the header in open mode. */
    private record Person(String username, String displayName, String email) {
    }

    @Inject
    SecurityIdentity identity;

    @Inject
    PersonAccounts personAccounts;

    @Inject
    Access access;

    @Inject
    LaneRepository lanes;

    @Inject
    CurrentVertxRequest request;

    @ConfigProperty(name = "kanban.role-client", defaultValue = "cms-kanban")
    String roleClient;

    private Person person;
    private boolean personResolved;

    public boolean isAnonymous() {
        return access.isOpen() ? person() == null : identity.isAnonymous();
    }

    /**
     * Whether this is an anonymous HTTP request in open mode, whose writes carry no user (as opposed to a scheduled
     * job, which writes as {@code system}).
     */
    public boolean isGuest() {
        return access.isOpen() && request.getCurrent() != null && person() == null;
    }

    public String username() {
        if (access.isOpen()) {
            return person() == null ? null : person().username();
        }
        PersonAccounts.MainAccount main = mainAccount();
        return main != null ? main.username() : tokenUsername();
    }

    /** The token's {@code name} claim, or null; the main account's display name for a secondary account. */
    public String name() {
        if (access.isOpen()) {
            return person() == null ? null : person().displayName();
        }
        PersonAccounts.MainAccount main = mainAccount();
        if (main != null) {
            return main.displayName();
        }
        String name = claim("name");
        return name == null || name.isBlank() ? null : name;
    }

    /** The token's {@code name}, or the user name when the token has none. */
    public String displayName() {
        return name() != null ? name() : username();
    }

    public String email() {
        if (access.isOpen()) {
            return person() == null ? null : person().email();
        }
        PersonAccounts.MainAccount main = mainAccount();
        return main != null ? main.email() : claim("email");
    }

    /** Realm roles from {@code realm_access.roles}, or the identity's roles when the token carries none. */
    public List<String> roles() {
        if (access.isOpen()) {
            return List.of();
        }
        Set<String> roles = new TreeSet<>();
        if (token() != null && token().getClaim("realm_access") instanceof Map<?, ?> realmAccess
                && realmAccess.get("roles") instanceof Collection<?> list) {
            list.forEach(role -> roles.add(unquote(String.valueOf(role))));
        } else {
            roles.addAll(identity.getRoles());
        }
        return List.copyOf(roles);
    }

    /**
     * Client roles of the client {@code kanban.role-client} from {@code resource_access.<client>.roles}; empty in open
     * mode and when the token carries none.
     */
    public List<String> clientRoles() {
        if (access.isOpen() || token() == null) {
            return List.of();
        }
        Set<String> roles = new TreeSet<>();
        if (token().getClaim("resource_access") instanceof Map<?, ?> resourceAccess
                && resourceAccess.get(roleClient) instanceof Map<?, ?> client
                && client.get("roles") instanceof Collection<?> list) {
            list.forEach(role -> roles.add(unquote(String.valueOf(role))));
        }
        return List.copyOf(roles);
    }

    /**
     * Whether the caller is an administrator: always in open mode, else when the token lists the client role
     * {@value #ADMIN_ROLE} of {@code kanban.role-client}. Realm roles do not count.
     */
    public boolean isAdmin() {
        return access.isOpen() || clientRoles().contains(ADMIN_ROLE);
    }

    /** Expiry of the access token in epoch seconds, or 0 when unknown. */
    public long tokenExpiresAt() {
        return access.isOpen() || token() == null ? 0 : token().getExpirationTime();
    }

    /**
     * The person of the header, looked up once per request in a transaction of its own, so that the lookup is safe
     * also from inside a flush (audit fields).
     */
    private Person person() {
        if (!personResolved) {
            RoutingContext context = request.getCurrent();
            String header = context == null ? null : context.request().getHeader(PERSON_HEADER);
            person = header == null || header.isBlank() ? null : QuarkusTransaction.requiringNew().call(() -> lanes
                    .findByUsername(header.strip())
                    .map(LaneEntity::mainLane)
                    .filter(lane -> lane.active)
                    .map(lane -> new Person(lane.username, lane.displayName(), lane.email))
                    .orElse(null));
            personResolved = true;
        }
        return person;
    }

    private PersonAccounts.MainAccount mainAccount() {
        return personAccounts.mainOf(tokenUsername());
    }

    private String tokenUsername() {
        if (identity.isAnonymous()) {
            return null;
        }
        String preferred = claim("preferred_username");
        return preferred != null ? preferred : identity.getPrincipal().getName();
    }

    private String claim(String name) {
        if (token() == null) {
            return null;
        }
        Object value = token().getClaim(name);
        return value == null ? null : unquote(value.toString());
    }

    private JsonWebToken token() {
        return identity.getPrincipal() instanceof JsonWebToken jwt ? jwt : null;
    }

    private static String unquote(String value) {
        return value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")
                ? value.substring(1, value.length() - 1)
                : value;
    }
}
