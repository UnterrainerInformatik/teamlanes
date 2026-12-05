package at.elitezettl.kanban.notification;

import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class NotificationPendingRepository implements PanacheRepository<NotificationPendingEntity> {

    /** Every pending row, oldest first. */
    public List<NotificationPendingEntity> allInOrder() {
        return list("order by createdAt, id");
    }

    public List<NotificationPendingEntity> ofRecipient(String username) {
        return list("recipient = ?1 order by createdAt, id", username);
    }

    public long deleteOfRecipient(String username) {
        return delete("recipient", username);
    }
}
