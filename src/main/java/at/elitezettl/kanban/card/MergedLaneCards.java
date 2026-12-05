package at.elitezettl.kanban.card;

import java.util.List;

import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.lane.LaneMerged;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * Moves the cards of a lane that starts being merged into a main lane: open cards to the end of their priority block
 * in the main lane, in their order, the last lane of done cards, and the creator and last content editor of cards where
 * that was the secondary account.
 */
@ApplicationScoped
public class MergedLaneCards {

    @Inject
    CardRepository cards;

    @Inject
    BoardLock boardLock;

    void onMerge(@Observes LaneMerged event) {
        LaneEntity secondary = event.secondary();
        LaneEntity main = event.main();
        boardLock.acquire();
        List<CardEntity> mainCards = cards.openInLane(main);
        for (CardEntity card : cards.openInLane(secondary)) {
            card.lane = main;
            mainCards.add(CardService.blockEnd(mainCards, card.priority), card);
        }
        for (int i = 0; i < mainCards.size(); i++) {
            mainCards.get(i).position = i;
        }
        cards.flush();
        cards.update("lastLane = ?1 where done = true and lastLane = ?2", main, secondary);
        cards.update("createdBy = ?1, createdByName = ?2 where createdBy = ?3", main.username, main.displayName(),
                secondary.username);
        cards.update("contentChangedBy = ?1 where contentChangedBy = ?2", main.username, secondary.username);
    }
}
