package at.elitezettl.kanban.access;

/**
 * What a client needs to know before its first API call: the mode, in Keycloak mode where to sign in, the
 * installation's default language (the client's fallback when the browser names none of the supported languages) and
 * its default board (where the old kiosk address {@code /?kiosk=1} leads).
 */
public record AccessDto(String mode, String oidcUrl, String clientId, String defaultLanguage, String defaultBoard) {
}
