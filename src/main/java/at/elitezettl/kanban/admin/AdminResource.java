package at.elitezettl.kanban.admin;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.AdminGate;
import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.notification.TestMail;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/api/admin")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Administration", description = "Tasks reserved to administrators (client role admin of cms-kanban; "
        + "everyone in open mode).")
public class AdminResource {

    @Inject
    AdminGate adminGate;

    @Inject
    CurrentUser user;

    @Inject
    TestMail testMail;

    @POST
    @Path("test-mail")
    @Consumes(MediaType.APPLICATION_JSON)
    @Blocking
    @Operation(summary = "Send a test mail", description = "Sends one test mail to the given address through the "
            + "SMTP server of the notification mails, with their sender, in the installation's default language, "
            + "and waits for the mail server's answer (at most 30 seconds). 200 with sent true when the server "
            + "accepted it; 502 with the server's error (or why it could not be reached or did not answer in time) "
            + "when not. 409 without trying to send when mail is not available (no KANBAN_SMTP_HOST, or open mode). "
            + "400 when to is missing, empty or not one e-mail address. Only administrators may call it; anyone "
            + "else gets 403. Nothing is recorded as a notification and no setting changes.")
    public TestMailDto testMail(
            @RequestBody(description = "The address, such as {\"to\": \"georg.huber@cms-building.at\"}.")
            TestMailRequest request) {
        adminGate.require();
        String to = request == null || request.to() == null ? null : request.to().strip();
        if (to == null || to.isEmpty()) {
            throw ApiException.badRequest("to", "must be one e-mail address");
        }
        if (!EmailAddress.isValid(to)) {
            throw ApiException.badRequest("to", "'" + to + "' is not one e-mail address");
        }
        testMail.send(to, user.displayName() == null ? "?" : user.displayName());
        return new TestMailDto(true, to);
    }
}
