package at.elitezettl.kanban.board;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.card.BoardLock;
import at.elitezettl.kanban.card.CardRepository;
import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.lane.LaneEntity;
import at.elitezettl.kanban.live.BoardChanged;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Role protection of boards: who may see which board, and setting a board's role. A protected board is invisible to a
 * caller without its role, as if it did not exist.
 */
@ApplicationScoped
public class BoardAccess {

    @Inject
    BoardAccessRepository repository;

    @Inject
    BoardRepository boards;

    @Inject
    CardRepository cards;

    @Inject
    BoardLock boardLock;

    @Inject
    BoardMembers members;

    @Inject
    CurrentUser currentUser;

    @Inject
    Access access;

    @Inject
    Event<BoardChanged> boardChanged;

    /** What the caller of the current request may see. */
    @Transactional
    public BoardVisibility caller() {
        return forRoles(currentUser.clientRoles());
    }

    /** What a holder of {@code roles} may see, for streams that keep the roles they were opened with. */
    @Transactional
    public BoardVisibility forRoles(Collection<String> roles) {
        return new BoardVisibility(new HashSet<>(roles), repository.roles());
    }

    /**
     * @throws ApiException 404 naming {@value BoardName#FIELD} when the caller may not see {@code board}
     */
    public void checkVisible(BoardVisibility visibility, String board) {
        if (!visibility.canSee(board)) {
            throw notFound(board);
        }
    }

    /**
     * Checks that a card of {@code board} may go to {@code lane}: on a protected board only to a holder of its role.
     *
     * @param lane the target main lane, {@code null} for {@code Offen}
     * @throws ApiException 400 naming {@code assignee}
     */
    public void checkAssignee(String board, LaneEntity lane) {
        if (lane == null) {
            return;
        }
        String role = repository.findByIdOptional(board).map(entry -> entry.role).orElse(null);
        if (role != null && !members.holds(role, lane.username)) {
            throw ApiException.badRequest("assignee", lane.displayName() + " cannot see board " + board + ": only "
                    + "holders of the role " + role + " can be assigned its cards.");
        }
    }

    /**
     * The access of {@code name} for the caller.
     *
     * @throws ApiException 400 naming board for an invalid name, 404 for a protected board the caller may not see
     */
    public BoardAccessDto get(String name) {
        String board = BoardName.valid(name);
        String role = QuarkusTransaction.joiningExisting().call(() -> {
            BoardVisibility visibility = caller();
            checkVisible(visibility, board);
            return visibility.role(board);
        });
        return new BoardAccessDto(board, role, role == null ? List.of()
                : members.of(role).stream().sorted().toList());
    }

    /**
     * Protects {@code name} with {@code role}, or makes it public with {@code null}, and answers like {@link #get}.
     * A public board is protected only while it has no cards at all, and only with a role the caller holds; a
     * protected board is changed only by a holder of its role. A board that is not stored yet is stored.
     *
     * @throws ApiException 409 in open mode and for a board with cards; 400 naming role for an invalid role or one the
     *                      caller does not hold; 404 for a protected board the caller may not see
     */
    public BoardAccessDto set(String name, String role) {
        String board = BoardName.valid(name);
        if (access.isOpen()) {
            throw ApiException.conflict("Boards cannot be protected in open mode (KANBAN_AUTH_MODE=open): without "
                    + "sign-in nobody holds a role.");
        }
        String wanted = role == null ? null : BoardRole.valid(role);
        QuarkusTransaction.requiringNew().run(() -> store(board, wanted));
        if (wanted != null) {
            try {
                members.refresh(wanted);
            } catch (RuntimeException e) {
                // members.of() below tries again and answers empty holders while Keycloak is away
            }
        }
        return get(board);
    }

    private void store(String board, String role) {
        boardLock.acquire();
        BoardVisibility visibility = caller();
        checkVisible(visibility, board);
        BoardAccessEntity current = repository.findById(board);
        if (role != null && !visibility.roles().contains(role)) {
            throw ApiException.badRequest(BoardRole.FIELD, "You do not hold the role " + role + "; a board can only "
                    + "be protected with one of your own roles: " + String.join(", ", currentUser.clientRoles())
                    + ".");
        }
        if (current == null) {
            if (role == null) {
                return;
            }
            if (cards.count("board", board) > 0) {
                throw new ApiException(409, "Only a board without cards can be protected.",
                        Map.of(BoardName.FIELD, "Board " + board + " has cards; only a board without any card, open "
                                + "or done, can be protected."));
            }
            BoardAccessEntity entry = new BoardAccessEntity();
            entry.board = board;
            entry.role = role;
            repository.persist(entry);
            boards.ensure(board);
        } else if (role == null) {
            repository.delete(current);
        } else if (!Objects.equals(current.role, role)) {
            current.role = role;
        } else {
            return;
        }
        boardChanged.fire(new BoardChanged("board access changed"));
    }

    static ApiException notFound(String board) {
        return new ApiException(404, "There is no board '" + board + "'.",
                Map.of(BoardName.FIELD, "There is no board '" + board + "'."));
    }
}
