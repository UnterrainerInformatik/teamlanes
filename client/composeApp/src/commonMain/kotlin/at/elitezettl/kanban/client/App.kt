package at.elitezettl.kanban.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.api.BoardView
import at.elitezettl.kanban.client.auth.AccessConfig
import at.elitezettl.kanban.client.auth.AuthState
import at.elitezettl.kanban.client.auth.ClientSession
import at.elitezettl.kanban.client.auth.SignInFailure
import at.elitezettl.kanban.client.board.BoardListScreen
import at.elitezettl.kanban.client.board.BoardScreen
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.KioskBoardScreen
import at.elitezettl.kanban.client.board.WALL_WIDTH
import at.elitezettl.kanban.client.done.DoneScreen
import at.elitezettl.kanban.client.done.DoneStore
import at.elitezettl.kanban.client.personal.PersonalBoardScreen
import at.elitezettl.kanban.client.personal.PersonalBoardStore
import at.elitezettl.kanban.client.season.DECORATION_OFF
import at.elitezettl.kanban.client.season.SEASON_DECORATION_KEY
import at.elitezettl.kanban.client.theme.KanbanTheme
import at.elitezettl.kanban.client.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val THEME_KEY = "kanban.theme"

/**
 * Reads the access mode with [loadAccess] before anything else and then shows [content] for it. While the server
 * cannot be reached, `Server nicht erreichbar` with `Erneut versuchen` takes the place of the board.
 */
@Composable
fun Startup(
    preferences: Preferences,
    loadAccess: suspend () -> AccessConfig,
    content: @Composable (AccessConfig) -> Unit,
) {
    var access by remember { mutableStateOf<AccessConfig?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            access = loadAccess()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // The browser engine reports a failed fetch as kotlin.Error; a wrong answer as an exception
            failed = true
        }
    }
    val current = access
    if (current != null) {
        content(current)
    } else {
        KanbanTheme(storedTheme(preferences), wall = false) {
            if (failed) {
                Message(strings.serverUnreachable) { Button(onClick = { attempt++ }) { Text(strings.retry) } }
            } else {
                Message(strings.starting)
            }
        }
    }
}

/**
 * Root: signs in (Keycloak mode; open mode needs none), then shows what the address names ([router]): the board list, a board or its kiosk view, the personal board ([personal]) at `/me` or the done cards ([doneStore]) at `/done`; `Zurück zum Board` and the done cards' back link return to the board shown last. The theme
 * mode and the seasonal decoration's switch are kept in [preferences]. The route is read once the sign-in has restored the page's path and query.
 * [openPage] opens a page of this origin in a new tab.
 */
@Composable
fun App(
    auth: ClientSession,
    store: BoardStore,
    doneStore: DoneStore,
    router: Router,
    preferences: Preferences,
    openPage: (String) -> Unit,
    personal: PersonalBoardStore? = null,
) {
    var themeMode by remember { mutableStateOf(storedTheme(preferences)) }
    var decorationOn by remember { mutableStateOf(preferences.get(SEASON_DECORATION_KEY) != DECORATION_OFF) }
    fun selectDecoration(on: Boolean) {
        decorationOn = on
        preferences.set(SEASON_DECORATION_KEY, DECORATION_OFF.takeUnless { on })
    }
    val state by auth.state.collectAsState()
    val scope = rememberCoroutineScope()
    val route by router.route.collectAsState()
    val me by store.me.collectAsState()
    var lastBoard by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(auth) {
        if (auth.start() == AuthState.SignedIn) {
            router.refresh()
            store.start()
        }
    }
    LaunchedEffect(route) {
        when (val current = route) {
            is Route.Board -> {
                store.open(BoardView(current.name, current.kiosk))
                if (!current.kiosk) lastBoard = current.name
            }
            is Route.Done -> {
                store.close()
                doneStore.open(current.filters)
            }
            Route.BoardList, is Route.InvalidBoard, is Route.Personal -> store.close()
            null -> {}
        }
    }
    // The personal stream runs only on /me, outside the kiosk, and in open mode once a person is chosen
    val personalFilter = (route as? Route.Personal)?.takeIf { !it.kiosk }?.board
    val personalOpen = route is Route.Personal && !(route as Route.Personal).kiosk &&
        (!store.openMode || me?.username != null)
    // A person chosen in open mode clears the person until it is loaded again, which closes and reopens the stream
    LaunchedEffect(personalOpen, personalFilter) {
        if (personalOpen) {
            personal?.open(personalFilter)
        } else {
            personal?.close()
        }
    }
    fun back() = router.open(lastBoard?.let { "/$it" } ?: "/")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        KanbanTheme(themeMode, wall = maxWidth >= WALL_WIDTH) {
            when (val current = state) {
                AuthState.SignedIn -> when (val current = route) {
                    is Route.Board -> if (current.kiosk) KioskBoardScreen(
                        store, current.season, decorationOn, onSelectDecoration = ::selectDecoration,
                        onSetKiosk = router::setKiosk,
                    ) else BoardScreen(
                        store = store,
                        themeMode = themeMode,
                        onSelectTheme = { mode ->
                            themeMode = mode
                            preferences.set(THEME_KEY, themeMode.name.takeIf { themeMode != ThemeMode.SYSTEM })
                        },
                        onSignOut = { scope.launch { auth.signOut() } },
                        onOpenPage = openPage,
                        onOpenBoardList = { router.open("/") },
                        onOpenDone = { router.open(donePath(current.name)) },
                        seasonOverride = current.season,
                        decorationOn = decorationOn,
                        onSelectDecoration = ::selectDecoration,
                        onSetKiosk = router::setKiosk,
                        onOpenPersonal = { router.open(personalPath(null)) },
                    )
                    is Route.Done -> DoneScreen(
                        doneStore,
                        current.filters,
                        backLabel = lastBoard ?: strings.toBoardList,
                        onBack = ::back,
                        onFilters = router::showDone,
                        onOpenBoard = router::open,
                    )
                    is Route.Personal -> if (current.kiosk || personal == null) {
                        Message(strings.personalKiosk) {
                            Button(onClick = { router.setKiosk(false) }) { Text(strings.myCards) }
                        }
                    } else {
                        PersonalBoardScreen(
                            store = store,
                            personal = personal,
                            themeMode = themeMode,
                            onSelectTheme = { mode ->
                                themeMode = mode
                                preferences.set(THEME_KEY, themeMode.name.takeIf { themeMode != ThemeMode.SYSTEM })
                            },
                            onSignOut = { scope.launch { auth.signOut() } },
                            onOpenPage = openPage,
                            onBack = ::back,
                            onSetFilter = router::setPersonalFilter,
                            onOpenDone = { router.open(donePath(personalFilter)) },
                            seasonOverride = current.season,
                            decorationOn = decorationOn,
                            onSelectDecoration = ::selectDecoration,
                            onSetKiosk = router::setKiosk,
                        )
                    }
                    Route.BoardList -> BoardListScreen(store, onOpen = router::open)
                    is Route.InvalidBoard -> Message(strings.invalidBoard) {
                        Button(onClick = { router.open("/") }) { Text(strings.toBoardList) }
                    }
                    null -> Message(strings.signingIn)
                }
                AuthState.Waiting -> Message(strings.waitingForSignIn)
                is AuthState.Failed -> Message("${strings.signInFailed}: ${signInFailure(current.reason, strings)}") {
                    Button(onClick = { auth.requireSignIn() }) { Text(strings.signInAgain) }
                }
                AuthState.Starting, AuthState.Redirecting -> Message(strings.signingIn)
            }
        }
    }
}

private fun signInFailure(failure: SignInFailure, strings: Strings): String = when (failure) {
    is SignInFailure.Provider -> failure.description
    is SignInFailure.Rejected -> strings.signInRejected(failure.error)
    SignInFailure.Unreachable -> strings.signInUnreachable
}

private fun storedTheme(preferences: Preferences): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == preferences.get(THEME_KEY) } ?: ThemeMode.SYSTEM

@Composable
private fun Message(text: String, action: @Composable () -> Unit = {}) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text, style = MaterialTheme.typography.titleMedium)
            action()
        }
    }
}
