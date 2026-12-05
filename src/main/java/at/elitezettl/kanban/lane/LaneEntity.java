package at.elitezettl.kanban.lane;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A person lane: one per user of realm elite in Keycloak mode, one per person kept in the app in open mode. Lane {@code Offen} is not a row: a card without lane is in it.
 */
@Entity
@Table(name = "lane")
public class LaneEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "keycloak_id", nullable = false, unique = true, length = 64)
    public String keycloakId;

    @Column(nullable = false, unique = true)
    public String username;

    @Column(name = "first_name")
    public String firstName;

    @Column(name = "last_name")
    public String lastName;

    public String email;

    @Column(nullable = false)
    public boolean active;

    @Column(name = "synced_at", nullable = false)
    public Instant syncedAt;

    /** Colour of the lane, 0 to {@link LaneSync#COLOR_COUNT} - 1; assigned once by {@link LaneColors}, never changed. */
    @Column(name = "color_index")
    public Integer colorIndex;

    /**
     * Main lane of the same person when this is a secondary account, recomputed by every sync; {@code null} for a
     * lane of its own. A merged lane is hidden and takes no cards.
     */
    @ManyToOne
    @JoinColumn(name = "merged_into")
    public LaneEntity mergedInto;

    /** This lane, or the main lane when this one is merged into it. */
    public LaneEntity mainLane() {
        return mergedInto != null ? mergedInto : this;
    }

    /** First and last name, or the user name when both are empty. */
    public String displayName() {
        String name = ((firstName == null ? "" : firstName.strip()) + " " + (lastName == null ? "" : lastName.strip()))
                .strip();
        return name.isEmpty() ? username : name;
    }
}
