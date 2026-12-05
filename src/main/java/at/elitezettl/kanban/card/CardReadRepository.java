package at.elitezettl.kanban.card;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CardReadRepository implements PanacheRepositoryBase<CardReadEntity, CardReadEntity.Key> {

    /** Records that {@code username} read card {@code cardId} at {@code readAt}; repeating it moves the time on. */
    public void markRead(long cardId, String username, Instant readAt) {
        getEntityManager()
                .createNativeQuery("insert into card_read (card_id, username, read_at) values (?1, ?2, ?3) "
                        + "on duplicate key update read_at = values(read_at)")
                .setParameter(1, cardId)
                .setParameter(2, username)
                .setParameter(3, readAt)
                .executeUpdate();
    }

    /** When {@code username} last read each of the cards, by card id; cards never read are missing. */
    public Map<Long, Instant> readAt(String username, Collection<Long> cardIds) {
        Map<Long, Instant> result = new HashMap<>();
        if (username == null || cardIds.isEmpty()) {
            return result;
        }
        getEntityManager()
                .createQuery("select r.id.cardId, r.readAt from CardReadEntity r "
                        + "where r.id.username = :username and r.id.cardId in :ids", Object[].class)
                .setParameter("username", username)
                .setParameter("ids", cardIds)
                .getResultList()
                .forEach(row -> result.put((Long) row[0], (Instant) row[1]));
        return result;
    }
}
