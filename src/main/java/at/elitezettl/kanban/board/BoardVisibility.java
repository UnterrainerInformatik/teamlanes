package at.elitezettl.kanban.board;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which boards a caller may see: every public board, and a protected board only when the caller holds its role.
 * Computed per request (or per stream view) from the caller's client roles and the stored protections.
 *
 * @param roles           the caller's client roles of {@code kanban.role-client}; empty in open mode, so every
 *                        protected board is hidden there
 * @param protectedBoards the role of every protected board, by board name
 * @param kioskBoard      the board a wall screen shows, or {@code null}: on a wall screen every other protected board
 *                        is hidden too, since wall screens stand in shared rooms
 */
public record BoardVisibility(Set<String> roles, Map<String, String> protectedBoards, String kioskBoard) {

    public BoardVisibility {
        roles = Set.copyOf(roles);
        protectedBoards = Map.copyOf(protectedBoards);
    }

    public BoardVisibility(Set<String> roles, Map<String, String> protectedBoards) {
        this(roles, protectedBoards, null);
    }

    public boolean canSee(String board) {
        String role = protectedBoards.get(board);
        if (role == null) {
            return true;
        }
        return (kioskBoard == null || kioskBoard.equals(board)) && roles.contains(role);
    }

    /** The role that protects {@code board}, or {@code null} for a public board. */
    public String role(String board) {
        return protectedBoards.get(board);
    }

    /** The protected boards the caller may not see. */
    public Set<String> hidden() {
        return protectedBoards.keySet().stream().filter(board -> !canSee(board)).collect(Collectors.toSet());
    }

    /** The view of a wall screen showing {@code board}. */
    public BoardVisibility forKiosk(String board) {
        return new BoardVisibility(roles, protectedBoards, board);
    }
}
