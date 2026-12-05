package at.elitezettl.kanban.notification;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import at.elitezettl.kanban.language.Language;
import com.fasterxml.jackson.databind.JsonNode;

import at.elitezettl.kanban.common.ApiException;
import at.elitezettl.kanban.identity.CurrentUser;
import at.elitezettl.kanban.lane.LaneRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * The caller's notification switch, stored per person under the main account's user name, so every account and
 * browser of the person shares it. Both reading and setting remember the interface language the request names.
 */
@ApplicationScoped
public class NotificationService {

    @Inject
    CurrentUser currentUser;

    @Inject
    MailSettings settings;

    @Inject
    NotificationSettingRepository switches;

    @Inject
    NotificationPendingRepository pending;

    @Inject
    LaneRepository lanes;

    @Inject
    Clock clock;

    @Transactional
    public NotificationSettingDto get(String acceptLanguage) {
        if (!available()) {
            return new NotificationSettingDto(false, enabledOrDefault());
        }
        NotificationSettingEntity setting = switches.findById(currentUser.username());
        Language language = Language.fromAcceptLanguage(acceptLanguage).orElse(null);
        if (language != null && (setting == null || !language.tag().equals(setting.language))) {
            setting = setting != null ? setting : newSetting();
            setting.language = language.tag();
            setting.updatedAt = now();
        }
        return new NotificationSettingDto(true, setting == null || setting.enabled);
    }

    /**
     * Sets the caller's switch; switching off drops the caller's collected notifications.
     *
     * @throws ApiException 409 when the feature is not available to the caller, 400 for a body without a boolean
     *                      {@code enabled}
     */
    @Transactional
    public NotificationSettingDto set(JsonNode body, String acceptLanguage) {
        if (body == null || !body.isObject() || !body.has("enabled") || !body.get("enabled").isBoolean()) {
            throw ApiException.badRequest("enabled", "enabled is required: true or false.");
        }
        if (!available()) {
            throw ApiException.conflict("E-mail notifications are not available: the server sends no mail, or the "
                    + "caller has no e-mail address.");
        }
        boolean enabled = body.get("enabled").asBoolean();
        NotificationSettingEntity found = switches.findById(currentUser.username());
        NotificationSettingEntity setting = found != null ? found : newSetting();
        setting.enabled = enabled;
        Language.fromAcceptLanguage(acceptLanguage).ifPresent(language -> setting.language = language.tag());
        setting.updatedAt = now();
        if (!enabled) {
            pending.deleteOfRecipient(setting.username);
        }
        return new NotificationSettingDto(true, enabled);
    }

    /** Whether the installation sends mail and the caller's lane has an e-mail address to send it to. */
    private boolean available() {
        String username = currentUser.username();
        return settings.available() && username != null && lanes.findByUsername(username)
                .map(lane -> lane.email != null && !lane.email.isBlank())
                .orElse(false);
    }

    private boolean enabledOrDefault() {
        String username = currentUser.username();
        return username == null || switches.enabled(username);
    }

    private NotificationSettingEntity newSetting() {
        NotificationSettingEntity setting = new NotificationSettingEntity();
        setting.username = currentUser.username();
        setting.updatedAt = now();
        switches.persist(setting);
        return setting;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
