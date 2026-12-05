package at.elitezettl.kanban.personal;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import at.elitezettl.kanban.card.CardEntity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * The {@code personalLane} value of cards: the name of the personal lane the card's assignee keeps it in. A card whose
 * assignee has personal lanes but no valid place for it yet (assigned since the last visit) gets the inbox name, which
 * is where the next reconciliation puts it. Done and unassigned cards, and cards of people without personal lanes,
 * get none. Two queries for any number of cards.
 */
@ApplicationScoped
public class PersonalLabels {

    @Inject
    PersonalCardPlaceRepository places;

    @Inject
    PersonalLaneRepository lanes;

    /** The personal lane names by card id; cards without one are missing. */
    public Map<Long, String> of(Collection<CardEntity> cards) {
        Map<Long, String> owners = new HashMap<>();
        for (CardEntity card : cards) {
            String owner = owner(card);
            if (owner != null) {
                owners.put(card.id, owner);
            }
        }
        Map<Long, String> result = new HashMap<>();
        if (owners.isEmpty()) {
            return result;
        }
        for (PersonalCardPlaceRepository.Label label : places.labels(owners.keySet())) {
            if (label.owner().equals(owners.get(label.cardId()))) {
                result.put(label.cardId(), label.laneName());
            }
        }
        Set<String> withoutPlace = new HashSet<>();
        owners.forEach((cardId, owner) -> {
            if (!result.containsKey(cardId)) {
                withoutPlace.add(owner);
            }
        });
        Map<String, String> inboxes = lanes.inboxNames(withoutPlace);
        owners.forEach((cardId, owner) -> {
            if (!result.containsKey(cardId) && inboxes.containsKey(owner)) {
                result.put(cardId, inboxes.get(owner));
            }
        });
        return result;
    }

    /** User name of the main account the open card is assigned to, or {@code null}. */
    static String owner(CardEntity card) {
        return card.done || card.lane == null ? null : card.lane.mainLane().username;
    }
}
