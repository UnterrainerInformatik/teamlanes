package at.elitezettl.kanban.notification;

/**
 * The caller's notification switch.
 *
 * @param available whether this installation sends mail and the caller has an e-mail address
 * @param enabled   the caller's switch; on unless the person switched it off
 */
public record NotificationSettingDto(boolean available, boolean enabled) {
}
