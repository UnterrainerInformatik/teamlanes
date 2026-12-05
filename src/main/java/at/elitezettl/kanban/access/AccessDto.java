package at.elitezettl.kanban.access;

/**
 * What a client needs to know before its first API call: the mode, in Keycloak mode where to sign in, and the
 * installation's default language (the client's fallback when the browser names none of the supported languages).
 */
public record AccessDto(String mode, String oidcUrl, String clientId, String defaultLanguage) {
}
