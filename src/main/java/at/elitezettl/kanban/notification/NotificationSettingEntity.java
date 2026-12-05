package at.elitezettl.kanban.notification;

import java.time.Instant;

import at.elitezettl.kanban.language.Language;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The notification switch of one person, keyed by the user name of the person's main account. No row means switched
 * on, with the installation's default mail language.
 */
@Entity
@Table(name = "notification_setting")
public class NotificationSettingEntity {

    @Id
    @Column(nullable = false)
    public String username;

    @Column(nullable = false)
    public boolean enabled = true;

    /** Tag of a {@link Language}, from the person's last request to the notification endpoints; or null. */
    @Column(length = 8)
    public String language;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
