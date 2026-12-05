package at.elitezettl.kanban.personal;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import at.elitezettl.kanban.card.CardEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Where a card stands on its assignee's personal board. A card has at most one place; a place whose owner is no
 * longer the card's assignee, or whose card is done, is stale and dropped by {@link PersonalBoardService}. Deleting the
 * card or the lane deletes the place.
 */
@Entity
@Table(name = "personal_card_place", indexes = {
        @Index(name = "ix_personal_card_place_owner", columnList = "owner"),
        @Index(name = "ix_personal_card_place_lane_id", columnList = "lane_id") })
public class PersonalCardPlaceEntity {

    @Id
    @Column(name = "card_id")
    public Long cardId;

    @MapsId
    @OneToOne(optional = false)
    @JoinColumn(name = "card_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    public CardEntity card;

    /** User name of the main account whose personal board this place belongs to. */
    @Column(nullable = false)
    public String owner;

    @ManyToOne(optional = false)
    @JoinColumn(name = "lane_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    public PersonalLaneEntity lane;

    /** Zero-based place in the lane, dense per lane. */
    @Column(nullable = false)
    public int position;
}
