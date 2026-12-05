package at.elitezettl.kanban.board;

import java.util.List;

/**
 * The access of one board: {@code role} protects it ({@code null}: public), {@code members} are the user names of the
 * people who hold the role (main accounts, sorted; empty for a public board).
 */
public record BoardAccessDto(String board, String role, List<String> members) {
}
