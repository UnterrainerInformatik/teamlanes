package at.elitezettl.kanban.personal;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PersonalLaneRepository implements PanacheRepository<PersonalLaneEntity> {

    /** The lanes of {@code owner} in position order; empty for a person who never opened the personal board. */
    public List<PersonalLaneEntity> ofOwner(String owner) {
        return list("owner = ?1 order by position, id", owner);
    }

    /** Name of the inbox (first lane) of each of the owners that has personal lanes, by owner. */
    public Map<String, String> inboxNames(Collection<String> owners) {
        Map<String, String> result = new HashMap<>();
        if (owners.isEmpty()) {
            return result;
        }
        getEntityManager()
                .createQuery("select l.owner, l.name from PersonalLaneEntity l where l.owner in :owners "
                        + "order by l.position desc, l.id desc", Object[].class)
                .setParameter("owners", owners)
                .getResultList()
                .forEach(row -> result.put((String) row[0], (String) row[1]));
        return result;
    }
}
