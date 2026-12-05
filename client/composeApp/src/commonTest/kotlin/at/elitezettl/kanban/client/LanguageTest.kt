package at.elitezettl.kanban.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LanguageTest {

    @Test
    fun austrianBrowserIsGerman() {
        assertEquals(Language.DE, resolveLanguage(null, null, listOf("de-AT", "en")))
    }

    @Test
    fun unsupportedBrowserLanguagesFallBackToTheInstallationDefault() {
        assertEquals(Language.DE, resolveLanguage(null, null, listOf("pt-BR", "nl"), Language.DE))
        assertEquals(Language.FR, resolveLanguage(null, null, listOf("pt-BR"), Language.FR))
        assertEquals(Language.DE, resolveLanguage(null, null, emptyList()))
    }

    @Test
    fun supportedBrowserLanguageBeatsTheDefault() {
        assertEquals(Language.EN, resolveLanguage(null, null, listOf("en-US"), Language.DE))
    }

    @Test
    fun ukrainianBrowser() {
        assertEquals(Language.UK, resolveLanguage(null, null, listOf("uk-UA", "ru"), Language.DE))
    }

    @Test
    fun defaultFromTheServerAppliesOnlyWhenNothingElseDecided() {
        val applied = mutableListOf<Language>()
        val unsupported = LanguageState(MemoryPreferences(), null, listOf("pt-BR"), applied::add)
        assertEquals(Language.DE, unsupported.language.value)

        unsupported.setDefault(Language.FR)

        assertEquals(Language.FR, unsupported.language.value)
        assertEquals(Language.FR, unsupported.system.value)
        assertEquals(listOf(Language.DE, Language.FR), applied)

        val english = LanguageState(MemoryPreferences(), null, listOf("en-US"))
        english.setDefault(Language.FR)
        assertEquals(Language.EN, english.language.value)

        val pinned = LanguageState(MemoryPreferences(), "it", listOf("pt-BR"))
        pinned.setDefault(Language.FR)
        assertEquals(Language.IT, pinned.language.value)
    }

    @Test
    fun unknownDefaultKeepsTheProvisionalOne() {
        val state = LanguageState(MemoryPreferences(), null, listOf("pt-BR"))

        state.setDefault(Language.of("xx"))

        assertEquals(Language.DE, state.language.value)
    }

    @Test
    fun systemIgnoresTheStoredChoiceAndThePin() {
        val preferences = MemoryPreferences()
        preferences.set(LANGUAGE_KEY, "en")
        val state = LanguageState(preferences, "it", listOf("de-AT"))

        assertEquals(Language.IT, state.language.value)
        assertEquals(Language.DE, state.system.value)
    }

    @Test
    fun firstSupportedBrowserLanguageWins() {
        assertEquals(Language.IT, resolveLanguage(null, null, listOf("pt-BR", "it-CH", "de")))
    }

    @Test
    fun storedChoiceWinsOverTheBrowser() {
        assertEquals(Language.ES, resolveLanguage(null, "es", listOf("de-AT")))
    }

    @Test
    fun addressWinsOverTheStoredChoice() {
        assertEquals(Language.DE, resolveLanguage("de", "en", listOf("en-US")))
    }

    @Test
    fun unknownCodesAreIgnored() {
        assertEquals(Language.FR, resolveLanguage("xx", "pt", listOf("fr-BE")))
        assertNull(Language.of("klingon"))
        assertNull(Language.of(""))
    }

    @Test
    fun pinnedLanguageIsNotStored() {
        val preferences = MemoryPreferences()
        val applied = mutableListOf<Language>()
        val state = LanguageState(preferences, "de", listOf("en"), applied::add)

        assertEquals(Language.DE, state.language.value)
        assertNull(state.choice.value)
        assertNull(preferences.get(LANGUAGE_KEY))
        assertEquals(listOf(Language.DE), applied)
    }

    @Test
    fun choiceIsStoredAppliedAndSurvivesAReload() {
        val preferences = MemoryPreferences()
        val applied = mutableListOf<Language>()
        val state = LanguageState(preferences, null, listOf("de-AT"), applied::add)

        state.choose(Language.ES)

        assertEquals(Language.ES, state.language.value)
        assertEquals(StringsEs, state.strings)
        assertEquals("es", preferences.get(LANGUAGE_KEY))
        assertEquals(listOf(Language.DE, Language.ES), applied)
        assertEquals(Language.ES, LanguageState(preferences, null, listOf("de-AT")).language.value)
    }

    @Test
    fun systemRemovesTheChoice() {
        val preferences = MemoryPreferences()
        val state = LanguageState(preferences, null, listOf("de"))
        state.choose(Language.EN)

        state.choose(null)

        assertEquals(Language.DE, state.language.value)
        assertNull(state.choice.value)
        assertNull(preferences.get(LANGUAGE_KEY))
    }

    @Test
    fun choiceInTheMenuReplacesThePinnedLanguageOnThisPage() {
        val state = LanguageState(MemoryPreferences(), "de", listOf("en"))

        state.choose(Language.IT)

        assertEquals(Language.IT, state.language.value)
    }

    @Test
    fun nativeNames() {
        assertEquals(
            listOf("English", "Deutsch", "Français", "Italiano", "Español", "Українська"),
            Language.entries.map { it.nativeName },
        )
    }

    @Test
    fun openLaneAndSeasonsAreTranslated() {
        assertEquals(
            listOf("Open", "Offen", "Ouvert", "Aperto", "Abierto", "Відкрито"),
            Language.entries.map { it.strings.openLane },
        )
        assertEquals("Natale", StringsIt.seasonName("christmas", "Weihnachten"))
        assertEquals("Різдво", StringsUk.seasonName("christmas", "Weihnachten"))
        assertEquals("Neu", StringsIt.seasonName("unknown", "Neu"))
    }

    @Test
    fun menuSectionTitles() {
        assertEquals(
            listOf("Language", "Sprache", "Langue", "Lingua", "Idioma", "Мова"),
            Language.entries.map { it.strings.languageTitle },
        )
    }

    @Test
    fun ukrainianPluralForms() {
        val forms = listOf(1, 3, 5, 11, 12, 21, 22, 25).map { ukrainianPlural(it, "one", "few", "many") }
        assertEquals(listOf("one", "few", "many", "many", "many", "one", "few", "many"), forms)
        assertEquals("1 ваша", StringsUk.mineOnBoard(1))
        assertEquals("3 ваші", StringsUk.mineOnBoard(3))
        assertEquals("5 ваших", StringsUk.mineOnBoard(5))
        assertEquals("21 ваша", StringsUk.mineOnBoard(21))
    }
}
