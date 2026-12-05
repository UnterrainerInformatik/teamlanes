package at.elitezettl.kanban.identity;

import java.util.List;

/**
 * Who the caller is: from the token in Keycloak mode, from the chosen person in open mode. {@code admin} tells whether
 * the caller is an administrator (always in open mode); {@code boardRoles} are the caller's client roles, which can
 * protect a board (empty in open mode).
 */
public record MeDto(String username, String displayName, String email, List<String> roles, boolean admin,
        List<String> boardRoles) {
}
