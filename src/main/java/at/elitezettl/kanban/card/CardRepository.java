package at.elitezettl.kanban.card;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import at.elitezettl.kanban.lane.LaneEntity;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.TypedQuery;

@ApplicationScoped
public class CardRepository implements PanacheRepository<CardEntity> {

    /** Escape character of the full-text {@code LIKE}; not a backslash, which MariaDB string literals treat specially. */
    private static final char LIKE_ESCAPE = '!';

    /** Open cards of one lane ({@code null} = {@code Offen}) in lane order. */
    public List<CardEntity> openInLane(LaneEntity lane) {
        return lane == null
                ? list("done = false and lane is null order by position, id")
                : list("done = false and lane = ?1 order by position, id", lane);
    }

    /** All open cards, with their lanes. */
    public List<CardEntity> allOpen() {
        return find("select c from CardEntity c left join fetch c.lane where c.done = false order by c.position, c.id")
                .list();
    }

    /** One page of the done cards matching {@code filter}, the most recently finished first (ties: higher id first). */
    List<CardEntity> done(DoneCardFilter filter, int limit, int offset) {
        Map<String, Object> parameters = new HashMap<>();
        String where = doneWhere(filter, parameters);
        TypedQuery<CardEntity> query = getEntityManager().createQuery("select c from CardEntity c left join c.lastLane l"
                + where + " order by c.doneAt desc, c.id desc", CardEntity.class);
        parameters.forEach(query::setParameter);
        return query.setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    /** Number of done cards matching {@code filter}. */
    long countDone(DoneCardFilter filter) {
        Map<String, Object> parameters = new HashMap<>();
        String where = doneWhere(filter, parameters);
        TypedQuery<Long> query = getEntityManager().createQuery("select count(c) from CardEntity c left join c.lastLane l"
                + where, Long.class);
        parameters.forEach(query::setParameter);
        return query.getSingleResult();
    }

    private static String doneWhere(DoneCardFilter filter, Map<String, Object> parameters) {
        StringBuilder where = new StringBuilder(" where c.done = true");
        if (filter.noMatch()) {
            where.append(" and 1 = 0");
        }
        if (filter.board() != null) {
            where.append(" and c.board = :board");
            parameters.put("board", filter.board());
        }
        if (!filter.hidden().isEmpty()) {
            where.append(" and c.board not in :hidden");
            parameters.put("hidden", filter.hidden());
        }
        if (filter.createdBy() != null) {
            where.append(" and c.createdBy = :createdBy");
            parameters.put("createdBy", filter.createdBy());
        }
        if (filter.openLane()) {
            where.append(" and c.lastLane is null");
        } else if (filter.lane() != null) {
            where.append(" and (l = :lane or l.mergedInto = :lane)");
            parameters.put("lane", filter.lane());
        }
        for (int i = 0; i < filter.words().size(); i++) {
            where.append(" and lower(cast(c.text as String)) like :word").append(i).append(" escape '").append(LIKE_ESCAPE).append("'");
            parameters.put("word" + i, "%" + escapeLike(filter.words().get(i)) + "%");
        }
        if (filter.doneFrom() != null) {
            where.append(" and c.doneAt >= :doneFrom");
            parameters.put("doneFrom", filter.doneFrom());
        }
        if (filter.doneBefore() != null) {
            where.append(" and c.doneAt < :doneBefore");
            parameters.put("doneBefore", filter.doneBefore());
        }
        return where.toString();
    }

    /** {@code word} with the {@code LIKE} wildcards and the escape character taken literally. */
    static String escapeLike(String word) {
        StringBuilder escaped = new StringBuilder(word.length());
        for (char c : word.toCharArray()) {
            if (c == '%' || c == '_' || c == LIKE_ESCAPE) {
                escaped.append(LIKE_ESCAPE);
            }
            escaped.append(c);
        }
        return escaped.toString();
    }
}
