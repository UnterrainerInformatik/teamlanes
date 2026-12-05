package at.elitezettl.kanban.common;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import at.elitezettl.kanban.identity.CurrentUser;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ManagedContext;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

/**
 * Fills the audit fields of {@link AuditedEntity}. Outside a request (scheduled jobs) the user is {@code system}; an
 * anonymous request in open mode leaves the user fields {@code null}.
 */
public class AuditListener {

    static final String SYSTEM = "system";

    @PrePersist
    void beforeCreate(AuditedEntity entity) {
        Instant now = now();
        String username = username();
        entity.createdAt = now;
        entity.createdBy = username;
        entity.createdByName = displayName();
        entity.updatedAt = now;
        entity.updatedBy = username;
    }

    @PreUpdate
    void beforeUpdate(AuditedEntity entity) {
        entity.updatedAt = now();
        entity.updatedBy = username();
    }

    private static Instant now() {
        return Arc.container().instance(Clock.class).get().instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static String username() {
        CurrentUser user = currentUser();
        if (user == null) {
            return SYSTEM;
        }
        if (user.isAnonymous()) {
            return user.isGuest() ? null : SYSTEM;
        }
        return user.username() == null ? SYSTEM : user.username();
    }

    private static String displayName() {
        CurrentUser user = currentUser();
        return user == null || user.isAnonymous() ? null : user.displayName();
    }

    private static CurrentUser currentUser() {
        ManagedContext requestContext = Arc.container().requestContext();
        if (!requestContext.isActive()) {
            return null;
        }
        return Arc.container().instance(CurrentUser.class).get();
    }
}
