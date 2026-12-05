package at.elitezettl.kanban.admin;

/**
 * Answer of {@code POST /api/admin/test-mail} when the mail server accepted the mail.
 */
public record TestMailDto(boolean sent, String to) {
}
