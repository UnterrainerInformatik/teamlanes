package at.elitezettl.kanban.common;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;

/**
 * Creation and modification data, set by {@link AuditListener} from the caller and never from a request body.
 */
@MappedSuperclass
@EntityListeners(AuditListener.class)
public abstract class AuditedEntity {

    @Column(name = "created_at", nullable = false, updatable = false)
    public Instant createdAt;

    /** {@code null} for a card created by an anonymous caller in open mode. */
    @Column(name = "created_by", updatable = false)
    public String createdBy;

    @Column(name = "created_by_name", updatable = false)
    public String createdByName;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    /** {@code null} after a change by an anonymous caller in open mode. */
    @Column(name = "updated_by")
    public String updatedBy;
}
