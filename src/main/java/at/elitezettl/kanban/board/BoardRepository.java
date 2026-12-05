package at.elitezettl.kanban.board;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import at.elitezettl.kanban.identity.CurrentUser;
import io.quarkus.arc.Arc;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class BoardRepository implements PanacheRepositoryBase<BoardEntity, String> {

    public static final String SYSTEM = "system";

    @Inject
    Clock clock;

    /**
     * Stores the board {@code name} unless it is stored already. Callers that race with a delete hold the
     * {@code BoardLock}.
     *
     * @return {@code true} when the board was created
     */
    public boolean ensure(String name) {
        return ensure(name, creator());
    }

    /**
     * Like {@link #ensure(String)}, with the creator given.
     *
     * @param createdBy {@value #SYSTEM} for the server's own steps
     */
    public boolean ensure(String name, String createdBy) {
        if (findById(name) != null) {
            return false;
        }
        BoardEntity board = new BoardEntity();
        board.name = name;
        board.createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        board.createdBy = createdBy;
        persist(board);
        return true;
    }

    private static String creator() {
        if (!Arc.container().requestContext().isActive()) {
            return SYSTEM;
        }
        CurrentUser user = Arc.container().instance(CurrentUser.class).get();
        return user.isAnonymous() ? null : user.username();
    }
}
