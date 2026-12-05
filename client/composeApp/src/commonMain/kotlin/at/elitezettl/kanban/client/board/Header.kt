package at.elitezettl.kanban.client.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.HELP_OVERVIEW
import at.elitezettl.kanban.client.Language
import at.elitezettl.kanban.client.LanguageState
import at.elitezettl.kanban.client.LocalLanguageState
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.season.DecorationSlot
import at.elitezettl.kanban.client.season.DecorationState
import at.elitezettl.kanban.client.season.Slot
import at.elitezettl.kanban.client.theme.Icons
import at.elitezettl.kanban.client.theme.LocalBoardColors
import at.elitezettl.kanban.client.theme.ThemeMode

/**
 * The header button between `+ Karte` and the user menu: `Meine Karten` on a board, `Zurück zum Board` on the personal
 * board ([onPersonal]); [enabled] is `false` for a guest in open mode, whose click opens `Ich bin …` instead.
 */
class MyCardsEntry(val onPersonal: Boolean, val enabled: Boolean, val onClick: () -> Unit)

/**
 * The lock after the board name: closed with [role] for a protected board, open for a public one (`null`); a click
 * calls [onClick], which is `null` at the wall.
 */
class AccessLock(val role: String?, val onClick: (() -> Unit)?)

/** The entries of the user menu that only open mode has: `Ich bin …` and `Personen verwalten …`. */
class OpenModeMenu(val onChoosePerson: () -> Unit, val onManagePeople: () -> Unit)

/** The section `Benachrichtigungen` of the user menu: the switch `E-Mail bei Änderungen` showing [enabled]. */
class NotificationsMenu(val enabled: Boolean, val onSetEnabled: (Boolean) -> Unit)

/**
 * The section `Verwaltung` of the user menu, for administrators only: `Termine …`, `Test-Mail …` and, with
 * [onReloadPeople] (not in open mode), `Personen und Rollen neu laden`.
 */
class AdminMenu(
    val onOpenSeasonDates: () -> Unit,
    val onOpenTestMail: () -> Unit,
    val onReloadPeople: (() -> Unit)? = null,
)

/**
 * The name of the open board ([boardName]; outside the kiosk a click on it calls [onOpenBoardList]), `n überfällig`, the out-of-date indicator, `+ Karte` and the user menu under the signed-in person's
 * [name] with help, theme, seasonal decoration and `Abmelden` (in open mode, [openMode], with `Ich bin …` and
 * `Personen verwalten …` first and without `Abmelden`; with [notifications] the section `Benachrichtigungen`
 * after `Ansicht`; with [admin] the section `Verwaltung` after those). On a phone ([compact]) the label of `+ Karte` is dropped and the menu shows
 * a person icon; at the wall ([kiosk]) only board name, overdue count and indicator are shown. [freeSpace] goes on
 * the free space between texts and controls, where the seasonal decoration draws. [onOpenPage] opens the help
 * overview in a new tab. While [unreadCount] is above 0 an icon with the count stands at the right end; [onOpenUnread]
 * opens the first unread card. [myCards] is the button between `+ Karte` and the user menu (only its icon on a
 * phone); without [showNewCard] (the personal board) `+ Karte` is left out. With [access] the board's lock follows the
 * name.
 */
@Composable
fun Header(
    boardName: String?,
    overdueCount: Int,
    unreadCount: Int,
    outdatedSince: String?,
    outdated: Boolean,
    name: String?,
    themeMode: ThemeMode,
    compact: Boolean,
    kiosk: Boolean,
    onNewCard: () -> Unit,
    onOpenUnread: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onOpenPage: (String) -> Unit,
    onOpenBoardList: () -> Unit,
    onOpenDone: (() -> Unit)? = null,
    decorationOn: Boolean = true,
    onSelectDecoration: (Boolean) -> Unit = {},
    onSetKiosk: (Boolean) -> Unit = {},
    openMode: OpenModeMenu? = null,
    notifications: NotificationsMenu? = null,
    admin: AdminMenu? = null,
    freeSpace: Modifier = Modifier,
    myCards: MyCardsEntry? = null,
    showNewCard: Boolean = true,
    access: AccessLock? = null,
) {
    val colors = LocalBoardColors.current
    val toBoardListLabel = "${strings.toBoardList}: ${boardName.orEmpty()}"
    Row(
        // A phone needs the room: overdue count, `+` and the user menu side by side in 360 dp
        Modifier.fillMaxWidth().padding(horizontal = if (compact) 8.dp else 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 12.dp),
    ) {
        Text(
            boardName ?: strings.boardTitle,
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (kiosk) {
                Modifier
            } else {
                // A pill like the other header buttons, so hover and press look the same
                Modifier.semantics { contentDescription = toBoardListLabel }
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onOpenBoardList)
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            },
        )
        access?.let { LockButton(it, compact) }
        if (overdueCount > 0) {
            Surface(shape = RoundedCornerShape(50), color = colors.overdue) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Clock, contentDescription = null, tint = colors.onOverdue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.overdueCount(overdueCount), color = colors.onOverdue, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (outdated) {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.errorContainer) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        strings.outdated(outdatedSince),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // The free space between the texts and the controls; the seasonal decoration draws its motifs there
        Spacer(Modifier.weight(1f).then(freeSpace))
        if (kiosk) {
            // At the wall only the person icon, whose menu holds the kiosk and decoration switches
            UserMenu(
                null, themeMode, onSelectTheme, onSignOut, onOpenPage,
                decorationOn, onSelectDecoration, kiosk = true, onSetKiosk = onSetKiosk,
                openMode = openMode,
            )
        }
        if (!kiosk) {
            if (showNewCard) {
                Button(onClick = onNewCard) {
                    Icon(Icons.Add, contentDescription = strings.newCard)
                    if (!compact) {
                        Spacer(Modifier.width(6.dp))
                        Text(strings.newCard)
                    }
                }
            }
            myCards?.let { entry ->
                MyCardsButton(entry, compact, onGuestClick = openMode?.onChoosePerson ?: {})
            }
            UserMenu(
                name.takeUnless { compact }, themeMode, onSelectTheme, onSignOut, onOpenPage,
                decorationOn, onSelectDecoration, kiosk = false, onSetKiosk = onSetKiosk,
                openMode = openMode, notifications = notifications, admin = admin, onOpenDone = onOpenDone,
            )
            if (unreadCount > 0) UnreadButton(unreadCount, onOpenUnread)
        }
    }
}

/**
 * The header's background: the season's tint and the decoration's slots behind and over [content], or the plain
 * header without a decoration.
 */
@Composable
fun SeasonalHeader(decoration: DecorationState?, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().then(if (decoration != null) Modifier.background(decoration.tint.header) else Modifier)) {
        DecorationSlot(Slot.HEADER_BACK, Modifier.matchParentSize())
        content()
        DecorationSlot(Slot.HEADER_OVER, Modifier.matchParentSize())
    }
}

/**
 * The board's lock as a pill: a closed lock and the role (truncated) for a protected board, an open lock for a public
 * one, heard as `Nur für Rolle <role>` / `Für alle sichtbar`. Clickable only with [AccessLock.onClick].
 */
@Composable
private fun LockButton(lock: AccessLock, compact: Boolean) {
    val label = lock.role?.let(strings::onlyForRoleNamed) ?: strings.visibleToEveryone
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val onClick = lock.onClick
    Row(
        Modifier.widthIn(max = if (compact) 96.dp else 200.dp)
            .clip(RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = label
                if (onClick != null) role = Role.Button
            }
            .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            if (lock.role != null) Icons.Lock else Icons.LockOpen,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(if (compact) 16.dp else 20.dp),
        )
        lock.role?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * `Meine Karten` (or `Zurück zum Board` on the personal board) as an outlined button, only its icon on a phone
 * ([compact]); a guest's click ([MyCardsEntry.enabled] false) calls [onGuestClick].
 */
@Composable
private fun MyCardsButton(entry: MyCardsEntry, compact: Boolean, onGuestClick: () -> Unit) {
    val label = if (entry.onPersonal) strings.backToBoard else strings.myCards
    val icon = if (entry.onPersonal) Icons.ArrowBack else Icons.ViewColumn
    val onClick = if (entry.enabled || entry.onPersonal) entry.onClick else onGuestClick
    if (compact) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
        }
    } else {
        OutlinedButton(onClick = onClick) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, maxLines = 1)
        }
    }
}

/** The unread icon with [count] as a badge; the label names the count for screen readers. */
@Composable
private fun UnreadButton(count: Int, onClick: () -> Unit) {
    val label = strings.unreadCount(count)
    IconButton(onClick = onClick, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label }) {
        BadgedBox(badge = { Badge { Text(count.toString()) } }) {
            Icon(Icons.MarkEmailUnread, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * The signed-in person's [name] with a drop-down arrow, or a person icon without a name (phone, or before `/api/me`
 * answers). The menu holds `KI-Tools verbinden …` (the help overview), the theme choice with the current [themeMode]
 * checked, the switches `Kiosk-Modus` ([kiosk]) and `Saison-Deko` ([decorationOn]), and `Abmelden`; every choice
 * closes it. `Erledigte Karten` ([onOpenDone], when given) comes first. In open mode
 * ([openMode]) `Ich bin …` and `Personen verwalten …` follow and `Abmelden` is left out. With [notifications] (the
 * server sends mail to the caller) the section `Benachrichtigungen` follows `Ansicht`, and for an administrator
 * ([admin]) the section `Verwaltung` with `Termine …` and `Test-Mail …` after that. In kiosk mode it holds the two
 * switches only.
 */
@Composable
private fun UserMenu(
    name: String?,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onOpenPage: (String) -> Unit,
    decorationOn: Boolean,
    onSelectDecoration: (Boolean) -> Unit,
    kiosk: Boolean,
    onSetKiosk: (Boolean) -> Unit,
    openMode: OpenModeMenu?,
    notifications: NotificationsMenu? = null,
    admin: AdminMenu? = null,
    onOpenDone: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        if (name == null) {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Person, contentDescription = strings.userMenu, tint = MaterialTheme.colorScheme.primary)
            }
        } else {
            TextButton(onClick = { expanded = true }) {
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.ArrowDropDown, contentDescription = strings.userMenu)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (kiosk) {
                SwitchItem(strings.kioskMode, true) { choose { onSetKiosk(false) } }
                SwitchItem(strings.seasonTitle, decorationOn) { choose { onSelectDecoration(!decorationOn) } }
                return@DropdownMenu
            }
            if (onOpenDone != null) {
                DropdownMenuItem(
                    text = { Text(strings.doneCards) },
                    onClick = { choose(onOpenDone) },
                    leadingIcon = { Spacer(Modifier.size(24.dp)) },
                )
                HorizontalDivider()
            }
            if (openMode != null) {
                DropdownMenuItem(
                    text = { Text(strings.choosePerson) },
                    onClick = { choose(openMode.onChoosePerson) },
                    leadingIcon = { Icon(Icons.Person, contentDescription = null) },
                )
                DropdownMenuItem(
                    text = { Text(strings.managePeople) },
                    onClick = { choose(openMode.onManagePeople) },
                    leadingIcon = { Spacer(Modifier.size(24.dp)) },
                )
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(strings.helpEntry) },
                onClick = { choose { onOpenPage(HELP_OVERVIEW) } },
                leadingIcon = { Spacer(Modifier.size(24.dp)) },
            )
            HorizontalDivider()
            LocalLanguageState.current?.let { language ->
                LanguageItem(language) { entry -> choose { language.choose(entry) } }
                HorizontalDivider()
            }
            SectionTitle(strings.themeTitle)
            // One line: System | Hell | Dunkel as a three-way switch
            SingleChoiceSegmentedButtonRow(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = mode == themeMode,
                        onClick = { choose { onSelectTheme(mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                        icon = {},
                    ) { Text(themeLabel(mode, strings), maxLines = 1) }
                }
            }
            HorizontalDivider()
            SectionTitle(strings.viewTitle)
            SwitchItem(strings.kioskMode, false) { choose { onSetKiosk(true) } }
            SwitchItem(strings.seasonTitle, decorationOn) { choose { onSelectDecoration(!decorationOn) } }
            if (notifications != null) {
                HorizontalDivider()
                SectionTitle(strings.notificationsTitle)
                SwitchItem(strings.emailOnChanges, notifications.enabled) {
                    choose { notifications.onSetEnabled(!notifications.enabled) }
                }
            }
            if (admin != null) {
                HorizontalDivider()
                SectionTitle(strings.adminTitle)
                DropdownMenuItem(
                    text = { Text(strings.seasonDates) },
                    onClick = { choose(admin.onOpenSeasonDates) },
                    leadingIcon = { Spacer(Modifier.size(24.dp)) },
                )
                DropdownMenuItem(
                    text = { Text(strings.testMail) },
                    onClick = { choose(admin.onOpenTestMail) },
                    leadingIcon = { Spacer(Modifier.size(24.dp)) },
                )
                admin.onReloadPeople?.let { onReloadPeople ->
                    DropdownMenuItem(
                        text = { Text(strings.reloadPeople) },
                        onClick = { choose(onReloadPeople) },
                        leadingIcon = { Spacer(Modifier.size(24.dp)) },
                    )
                }
            }
            if (openMode == null) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(strings.signOut) },
                    onClick = { choose(onSignOut) },
                    leadingIcon = { Icon(Icons.Logout, contentDescription = null) },
                )
            }
        }
    }
}

/** A menu entry with a switch at its end showing [checked]; a click anywhere on it calls [onToggle]. */
@Composable
private fun SwitchItem(label: String, checked: Boolean, onToggle: () -> Unit) {
    val state = if (checked) strings.decorationOn else strings.decorationOff
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onToggle,
        leadingIcon = { Spacer(Modifier.size(24.dp)) },
        // Scaled down so the entry keeps the height of a single-line menu item
        trailingIcon = { Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(0.75f)) },
        modifier = Modifier.semantics { stateDescription = state },
    )
}

/** A menu entry with a check mark in front when [isSelected]; a click calls [onClick]. */
@Composable
private fun ChoiceItem(label: String, isSelected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = {
            if (isSelected) Icon(Icons.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
        },
        modifier = Modifier.semantics { selected = isSelected },
    )
}

/**
 * The language line of the user menu: the heading `Sprache` and a drop-down field with the current choice of
 * [language] (`System (Deutsch)` while there is none). The field opens a list of `System` and the languages by their own
 * names, the current choice checked; choosing calls [onChoose] with the language, or `null` for `System`. `Esc` or a
 * click outside closes only the list.
 */
@Composable
private fun LanguageItem(language: LanguageState, onChoose: (Language?) -> Unit) {
    val choice by language.choice.collectAsState()
    val system by language.system.collectAsState()
    var listOpen by remember { mutableStateOf(false) }
    val systemLabel = "${strings.languageSystem} (${system.nativeName})"
    val current = choice?.nativeName ?: systemLabel
    fun pick(entry: Language?) {
        listOpen = false
        onChoose(entry)
    }
    Box {
        DropdownMenuItem(
            text = { Text(strings.languageTitle, style = MaterialTheme.typography.labelLarge) },
            onClick = { listOpen = true },
            trailingIcon = {
                Row(
                    Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(current, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Icon(Icons.ArrowDropDown, contentDescription = null)
                }
            },
            modifier = Modifier.semantics {
                role = Role.DropdownList
                stateDescription = current
            },
        )
        DropdownMenu(expanded = listOpen, onDismissRequest = { listOpen = false }) {
            ChoiceItem(systemLabel, choice == null) { pick(null) }
            Language.entries.forEach { entry ->
                ChoiceItem(entry.nativeName, choice == entry) { pick(entry) }
            }
        }
    }
}

/** A disabled entry that titles the following section of a menu. */
@Composable
private fun SectionTitle(title: String) {
    DropdownMenuItem(
        text = { Text(title, style = MaterialTheme.typography.labelLarge) },
        onClick = {},
        enabled = false,
    )
}

private fun themeLabel(mode: ThemeMode, strings: Strings) = when (mode) {
    ThemeMode.SYSTEM -> strings.themeSystem
    ThemeMode.LIGHT -> strings.themeLight
    ThemeMode.DARK -> strings.themeDark
}
