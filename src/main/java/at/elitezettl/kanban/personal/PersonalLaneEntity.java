package at.elitezettl.kanban.personal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * One lane of a person's personal board. Positions are dense per owner ({@code 0 .. n-1}); the lane at position 0 is
 * the inbox.
 */
@Entity
@Table(name = "personal_lane", indexes = @Index(name = "ix_personal_lane_owner", columnList = "owner"))
public class PersonalLaneEntity {

    /** Upper bound for a lane name after trimming. */
    public static final int MAX_NAME_LENGTH = 40;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    /** User name of the person's main account. */
    @Column(nullable = false)
    public String owner;

    @Column(nullable = false, length = MAX_NAME_LENGTH)
    public String name;

    @Column(nullable = false)
    public int position;
}
