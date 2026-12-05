package at.elitezettl.kanban.notification;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import at.elitezettl.kanban.card.NoticeKind;
import at.elitezettl.kanban.language.Language;
import io.quarkus.qute.Location;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import io.quarkus.qute.i18n.Localized;
import io.quarkus.qute.i18n.MessageBundles;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Renders the collected notifications of one person into one mail: one entry per card, with every kind of change and
 * every acting person, the card's latest title, its board and a link to the board.
 */
@ApplicationScoped
public class NotificationMail {

    /** A rendered mail. */
    public record Rendered(String subject, String text, String html) {
    }

    /** One card in the mail. */
    public record Entry(String title, String board, String link, List<String> changes) {
    }

    /** A kind of change with its target, the unit the acting persons are merged into. */
    private record Change(NoticeKind kind, String targetName) {
    }

    @Location("notification.txt")
    Template text;

    @Location("notification.html")
    Template html;

    @Inject
    MailSettings settings;

    /** @param rows the pending rows of one person, oldest first */
    public Rendered render(List<NotificationPendingEntity> rows, Language language) {
        NotificationMessages messages = MessageBundles.get(NotificationMessages.class,
                Localized.Literal.of(language.tag()));
        List<Entry> entries = entries(rows, messages);
        String subject = messages.subject(entries.size());
        return new Rendered(subject, data(text.instance(), subject, entries, messages, language).render(),
                data(html.instance(), subject, entries, messages, language).render());
    }

    private List<Entry> entries(List<NotificationPendingEntity> rows, NotificationMessages messages) {
        Map<Long, List<NotificationPendingEntity>> byCard = new LinkedHashMap<>();
        rows.forEach(row -> byCard.computeIfAbsent(row.cardId, id -> new ArrayList<>()).add(row));
        List<Entry> entries = new ArrayList<>();
        for (List<NotificationPendingEntity> cardRows : byCard.values()) {
            NotificationPendingEntity latest = cardRows.getLast();
            Map<Change, Set<String>> actors = new LinkedHashMap<>();
            cardRows.forEach(row -> actors.computeIfAbsent(new Change(row.kind, row.targetName),
                    change -> new LinkedHashSet<>()).add(row.actorName));
            List<String> changes = actors.entrySet().stream()
                    .map(change -> phrase(messages, change.getKey(), String.join(", ", change.getValue())))
                    .toList();
            entries.add(new Entry(latest.title, latest.board, settings.publicUrl() + "/" + latest.board, changes));
        }
        return entries;
    }

    private static String phrase(NotificationMessages messages, Change change, String actors) {
        return switch (change.kind()) {
            case ASSIGNED -> messages.assigned(actors);
            case UNASSIGNED -> messages.unassigned(Objects.requireNonNullElse(change.targetName(),
                    messages.openLane()), actors);
            case TEXT -> messages.text(actors);
            case DUE -> messages.due(actors);
            case PRIORITY -> messages.priority(actors);
            case DONE -> messages.done(actors);
            case REOPENED -> messages.reopened(actors);
            case DELETED -> messages.deleted(actors);
        };
    }

    private static TemplateInstance data(TemplateInstance instance, String subject, List<Entry> entries,
            NotificationMessages messages, Language language) {
        return instance.data("subject", subject)
                .data("language", language.tag())
                .data("intro", messages.intro())
                .data("entries", entries)
                .data("boardLabel", messages.boardLabel())
                .data("openBoard", messages.openBoard())
                .data("footer", messages.footer());
    }
}
