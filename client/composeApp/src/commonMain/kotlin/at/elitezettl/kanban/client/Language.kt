package at.elitezettl.kanban.client

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The languages of the interface: [code] as in `lang=` and `Accept-Language`, [nativeName] as the menu shows it. */
enum class Language(val code: String, val nativeName: String, val strings: Strings) {
    EN("en", "English", StringsEn),
    DE("de", "Deutsch", StringsDe),
    FR("fr", "Français", StringsFr),
    IT("it", "Italiano", StringsIt),
    ES("es", "Español", StringsEs),
    UK("uk", "Українська", StringsUk),
    ;

    companion object {
        /** The language of a code (`de`) or a language tag (`de-AT`) by its primary subtag; `null` when unknown. */
        fun of(tag: String?): Language? {
            val primary = tag?.trim()?.substringBefore('-')?.substringBefore('_')?.lowercase() ?: return null
            return entries.firstOrNull { it.code == primary }
        }
    }
}

/** `localStorage` key of the language chosen in the user menu; absent means `System`. Read by the help pages too. */
const val LANGUAGE_KEY = "kanban.language"

/** The address parameter that pins the language of a page without storing it. */
const val LANGUAGE_PARAMETER = "lang"

/**
 * Stands in for the installation's default language until `GET /api/access` names it, and when that call fails: the
 * backend's own default.
 */
val PROVISIONAL_DEFAULT_LANGUAGE = Language.DE

/**
 * The language shown: the address parameter [addressLang] first, then the [stored] choice, then the first of the
 * browser's preferred languages ([browserLanguages], `navigator.languages`) that is one of the six, else the
 * installation's [default]. Unknown codes are skipped at every step.
 */
fun resolveLanguage(
    addressLang: String?,
    stored: String?,
    browserLanguages: List<String>,
    default: Language = PROVISIONAL_DEFAULT_LANGUAGE,
): Language = Language.of(addressLang) ?: Language.of(stored) ?: systemLanguage(browserLanguages, default)

/** What `System` stands for: the first of the [browserLanguages] that is one of the six, else the [default]. */
fun systemLanguage(browserLanguages: List<String>, default: Language): Language =
    browserLanguages.firstNotNullOfOrNull(Language::of) ?: default

/**
 * The interface language of this page. [choice] is what the user menu stored (`null` for `System`); [language] is
 * what is shown, see [resolveLanguage]; [system] is what `System` stands for. The installation's default language is
 * [PROVISIONAL_DEFAULT_LANGUAGE] until [setDefault] names it. [onApply] is called with every language shown, from the
 * start on (the page's `lang` attribute in the browser).
 */
class LanguageState(
    private val preferences: Preferences,
    addressLang: String?,
    private val browserLanguages: List<String>,
    private val onApply: (Language) -> Unit = {},
) {
    private var pinned: Language? = Language.of(addressLang)

    private var default: Language = PROVISIONAL_DEFAULT_LANGUAGE

    private val _choice = MutableStateFlow(Language.of(preferences.get(LANGUAGE_KEY)))
    val choice: StateFlow<Language?> = _choice.asStateFlow()

    private val _language = MutableStateFlow(resolve())
    val language: StateFlow<Language> = _language.asStateFlow()

    private val _system = MutableStateFlow(systemLanguage(browserLanguages, default))
    val system: StateFlow<Language> = _system.asStateFlow()

    /** The texts of the language shown, for code outside the composition (notices, errors). */
    val strings: Strings get() = _language.value.strings

    init {
        onApply(_language.value)
    }

    /**
     * Stores [language] as the choice of this browser, or removes the choice for `null` (`System`), and shows it at
     * once. A language pinned by the address gives way to the choice on this page.
     */
    fun choose(language: Language?) {
        preferences.set(LANGUAGE_KEY, language?.code)
        _choice.value = language
        pinned = null
        apply()
    }

    /**
     * Sets the installation's default language from `GET /api/access`; it is shown only when neither the address,
     * the stored choice nor the browser named a language. A `null` [language] (an unknown code) keeps the current one.
     */
    fun setDefault(language: Language?) {
        if (language == null || language == default) return
        default = language
        _system.value = systemLanguage(browserLanguages, default)
        apply()
    }

    private fun apply() {
        val resolved = resolve()
        if (resolved == _language.value) return
        _language.value = resolved
        onApply(resolved)
    }

    private fun resolve(): Language = resolveLanguage(pinned?.code, _choice.value?.code, browserLanguages, default)
}

/** The texts of the current interface language; provided by [ProvideStrings]. */
val LocalStrings = staticCompositionLocalOf<Strings> { StringsEn }

/** Shorthand for [LocalStrings] in composables. */
val strings: Strings
    @Composable @ReadOnlyComposable
    get() = LocalStrings.current

/** The language state of the page, for the user menu's language section; provided by [ProvideStrings]. */
val LocalLanguageState = staticCompositionLocalOf<LanguageState?> { null }

/** Provides the texts of [state]'s language, and [state] itself, to [content]; a change of language recomposes it. */
@Composable
fun ProvideStrings(state: LanguageState, content: @Composable () -> Unit) {
    val language by state.language.collectAsState()
    CompositionLocalProvider(
        LocalStrings provides language.strings,
        LocalLanguageState provides state,
        content = content,
    )
}
