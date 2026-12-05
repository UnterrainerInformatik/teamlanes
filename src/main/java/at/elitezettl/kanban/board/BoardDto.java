package at.elitezettl.kanban.board;

import java.time.Instant;
import java.util.List;

/**
 * The view of one board: lane {@code Offen}, the caller's own lane (not in the kiosk view) and every person lane with
 * open cards of the board, in lane order. {@code focus} is true when the board has open cards; then
 * {@code overdueCardCount} (open cards with {@code overdue} true) and {@code unreadCardCount} (open cards with {@code unread} true for the caller) count only
 * the board's own cards, otherwise all cards of the view. {@code season} is the id of today's season (see
 * {@code SeasonService}), {@code null} when there is none. {@code role} is the role that protects the board,
 * {@code null} for a public board.
 */
public record BoardDto(String board, String role, boolean focus, List<BoardLaneDto> lanes, long overdueCardCount,
        long unreadCardCount, String season, Instant generatedAt) {
}
