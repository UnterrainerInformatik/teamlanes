package at.elitezettl.kanban.admin;

/**
 * Body of {@code POST /api/admin/test-mail}: the one address the test mail goes to.
 */
public record TestMailRequest(String to) {
}
