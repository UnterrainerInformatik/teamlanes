package at.elitezettl.kanban.notification;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class NotificationSettingRepository implements PanacheRepositoryBase<NotificationSettingEntity, String> {

    /** The person's switch; on when the person never set it. */
    public boolean enabled(String username) {
        NotificationSettingEntity setting = findById(username);
        return setting == null || setting.enabled;
    }
}
