package at.elitezettl.kanban.card;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.ColumnDefault;

import at.elitezettl.kanban.board.BoardName;
import at.elitezettl.kanban.common.AuditedEntity;
import at.elitezettl.kanban.lane.LaneEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A work item. Open cards have a lane ({@code null} = {@code Offen}) and a dense position in it; done cards have
 * neither and remember their last lane for reopening.
 */
@Entity
@Table(name = "card", indexes = {
        @Index(name = "ix_card_lane_id", columnList = "lane_id"),
        @Index(name = "ix_card_done", columnList = "done"),
        @Index(name = "ix_card_done_at", columnList = "done_at"),
        @Index(name = "ix_card_board", columnList = "board") })
public class CardEntity extends AuditedEntity {

    /** Upper bound for the trimmed text, a guard against accidental pastes; the column itself is a CLOB. */
    public static final int MAX_TEXT_LENGTH = 100000;

    /** Upper bound for the title (the first non-blank line), the size of the {@code title} column. */
    public static final int MAX_TITLE_LENGTH = 4000;

    /** Board of every card from before boards existed; the column default of {@link #board}. */
    static final String LEGACY_BOARD = "cms";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Lob
    @Column(nullable = false, columnDefinition = "longtext")
    public String text;

    /** First non-blank line of {@link #text}, trimmed; derived on every write. */
    @Column(nullable = false, length = MAX_TITLE_LENGTH)
    public String title;

    /**
     * Board the card was created on (see {@link BoardName}); never changes afterwards. The column default only filled
     * the rows from before boards existed, which belong to {@value #LEGACY_BOARD}; it is not the installation's default
     * board (see {@link at.elitezettl.kanban.board.DefaultBoard}).
     */
    @ColumnDefault("'" + LEGACY_BOARD + "'")
    @Column(nullable = false, length = BoardName.MAX_LENGTH)
    public String board;

    @ManyToOne
    @JoinColumn(name = "lane_id")
    public LaneEntity lane;

    /** Zero-based place in the lane; {@code null} while done. */
    public Integer position;

    /**
     * Calendar day the work is due, without a time: the card's one deadline, overdue from the day after it.
     * {@code null} exactly for a parked card.
     */
    @Column(name = "due_date")
    public LocalDate dueDate;

    /**
     * Block of the card in its lane: high on top, then normal, then parked. The default fills existing rows on schema
     * update.
     */
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'NORMAL'")
    @Column(nullable = false, length = 16)
    public CardPriority priority = CardPriority.NORMAL;

    @Column(nullable = false)
    public boolean done;

    @Column(name = "done_at")
    public Instant doneAt;

    @Column(name = "done_by")
    public String doneBy;

    /**
     * When and by whom the content (text, priority, due date) last changed, or the card was created
     * or reopened; set by {@link CardService} only, so moves, finishing and the server's own updates leave it alone.
     * {@code null} for cards from before read marks existed, which counts as read for everybody.
     */
    @Column(name = "content_changed_at")
    public Instant contentChangedAt;

    @Column(name = "content_changed_by")
    public String contentChangedBy;

    /** Lane the card was in when it was finished, for reopening. */
    @ManyToOne
    @JoinColumn(name = "last_lane_id")
    public LaneEntity lastLane;

    public void setText(String newText) {
        text = newText;
        title = CardRules.title(newText);
    }
}
