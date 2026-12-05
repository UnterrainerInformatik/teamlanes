package at.elitezettl.kanban.personal;

import java.util.Collection;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PersonalCardPlaceRepository implements PanacheRepositoryBase<PersonalCardPlaceEntity, Long> {

    /** A place with the name of its lane. */
    public record Label(long cardId, String owner, String laneName) {
    }

    /** The places of the cards, with owner and lane name; cards without a place are missing. */
    public List<Label> labels(Collection<Long> cardIds) {
        if (cardIds.isEmpty()) {
            return List.of();
        }
        return getEntityManager()
                .createQuery("select p.cardId, p.owner, l.name from PersonalCardPlaceEntity p join p.lane l "
                        + "where p.cardId in :ids", Object[].class)
                .setParameter("ids", cardIds)
                .getResultList().stream()
                .map(row -> new Label((Long) row[0], (String) row[1], (String) row[2]))
                .toList();
    }

    /** Every place of {@code owner}. */
    public List<PersonalCardPlaceEntity> ofOwner(String owner) {
        return list("owner", owner);
    }

    /** The places of the cards, whoever owns them. */
    public List<PersonalCardPlaceEntity> ofCards(Collection<Long> cardIds) {
        return cardIds.isEmpty() ? List.of() : list("cardId in ?1", cardIds);
    }
}
