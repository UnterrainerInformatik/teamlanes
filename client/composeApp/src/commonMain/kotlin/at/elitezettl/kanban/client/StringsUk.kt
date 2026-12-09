package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.markdown.HighlightColor
import at.elitezettl.kanban.client.season.Season

/**
 * Ukrainian. Counted nouns follow the Ukrainian plural ([ukrainianPlural]); texts about a person avoid gendered verb
 * forms (passive or noun phrases), as the person's gender is not known.
 */
object StringsUk : Strings {
    override val boardTitle = "TeamLanes"
    override val appTagline = "Хто над чим працює – і кого запитати?"
    override val openLane = "Відкрито"
    override val newCard = "Картка"
    override val signOut = "Вийти"
    override val themeSystem = "Система"
    override val themeLight = "Світла"
    override val themeDark = "Темна"
    override val overdue = "прострочено"
    override val emptyBoard = "Нічого робити – усі картки виконано."
    override val emptyLane = "Немає карток"
    override val loading = "Дошка завантажується …"
    override val boardListTitle = "Дошки"
    override val boardListLoading = "Дошки завантажуються …"
    override val boardListEmpty = "Щоб відкрити дошку, введіть угорі її назву."
    override val deleteBoard = "Видалити дошку"
    override val onlyForRole = "Лише для ролі"
    override val everyone = "Усі"
    override fun boardAccessTitle(board: String): String = "Доступ: $board"
    override fun onlyForRoleNamed(role: String): String = "Лише для ролі $role"
    override val visibleToEveryone = "Видно всім"
    override fun accessCardsWarning(role: String): String =
        "Картки людей без ролі $role залишаються за ними, але вони їх більше не бачать."
    override val save = "Зберегти"
    override val accessRoleNotHeld = "У тебе немає цієї ролі."
    override val accessInvalidName = "Недійсна назва: малі літери, цифри та -, не api, me, done …"
    override val accessNotFound = "Такої дошки немає, або в тебе немає до неї доступу."
    override val openBoard = "Відкрити дошку"
    override val openBoardHint = "Назва, напр. cms, elite, elektrik"
    override val open = "Відкрити"
    override val invalidBoard = "Неприпустима назва дошки"
    override val toBoardList = "До списку дошок"
    override val fieldBoard = "Дошка"
    override val signingIn = "Вхід …"
    override val waitingForSignIn = "Служба входу недоступна – нова спроба …"
    override val signInFailed = "Не вдалося увійти"
    override val signInAgain = "Увійти знову"
    override val userMenu = "Меню користувача"
    override val serverUnreachable = "Сервер недоступний"
    override val retry = "Спробувати знову"
    override val starting = "З’єднання …"
    override val guest = "Гість"
    override val choosePerson = "Я – …"
    override val choosePersonTitle = "Хто ви?"
    override val choosePersonHint = "Діє лише в цьому браузері. Ваша колонка тоді стоїть одразу після «Відкрито», " +
        "а нові картки мають ваше ім’я. Нічого не перевіряється."
    override val nobodyGuest = "Ніхто (гість)"
    override val managePeople = "Керувати людьми …"
    override val peopleTitle = "Люди"
    override val peopleNewName = "Ім’я, напр. Lena Gruber"
    override val peopleAdd = "Додати"
    override val peopleRename = "Перейменувати"
    override val peopleRemove = "Видалити"
    override val peopleEmpty = "Людей ще немає."
    override val peopleLoading = "Люди завантажуються …"
    override val peopleNameTaken = "Таке ім’я вже є."
    override val peopleNameEmpty = "Введіть ім’я."
    override val peopleNameTooLong = "Ім’я задовге (щонайбільше 80 символів)."
    override val peopleNotFound = "Цієї людини більше немає."
    override val peopleRemoveTitle = "Видалити людину?"

    override fun removePersonText(name: String, openCards: Int): String = when (openCards) {
        0 -> "$name буде видалено."
        1 -> "$name буде видалено. Відкрита картка залишається в колонці, доки її не виконають або не перемістять."
        else -> "$name буде видалено. " + ukrainianPlural(
            openCards,
            one = "$openCards відкрита картка залишається",
            few = "$openCards відкриті картки залишаються",
            many = "$openCards відкритих карток залишаються",
        ) + " в колонці, доки їх не виконають або не перемістять."
    }

    override val unread = "непрочитано"
    override val themeTitle = "Вигляд"
    override val helpEntry = "Підключити ШІ-інструменти …"
    override val seasonTitle = "Сезонне оформлення"
    override val viewTitle = "Перегляд"
    override val notificationsTitle = "Сповіщення"
    override val emailOnChanges = "Листи про зміни"
    override val kioskMode = "Режим кіоску"
    override val decorationOn = "Увімк."
    override val decorationOff = "Вимк."
    override val seasonDates = "Дати …"
    override val seasonDatesTitle = "Дати сезонів"
    override val seasonDatesHint = "Окрім календарних дат, дошка показує оформлення сезону в ці дні, наприклад " +
        "для різдвяної вечірки."
    override val seasonToday = "сьогодні"
    override val seasonNoExtra = "Немає додаткових дат"
    override val seasonAdd = "Додати"
    override val seasonRemove = "Видалити"
    override val seasonDate = "Дата"
    override val seasonInvalidDate = "Неправильна дата (ДД.ММ.РРРР)"
    override val seasonLoading = "Сезони завантажуються …"
    override val seasonLoadFailed = "Не вдалося завантажити сезони."

    override val myCards = "Мої картки"
    override val backToBoard = "Назад до дошки"
    override val personalKiosk = "Недоступно в режимі кіоску"
    override val personalGuest = "Спочатку оберіть у «Я – …», хто ви"
    override val personalLoading = "Мої картки завантажуються …"
    override val personalAllBoards = "Усі дошки"
    override val personalFilter = "Фільтр дошок"
    override val personalAddLane = "Колонка"
    override val personalAddLaneTitle = "Нова колонка"
    override val personalRenameLaneTitle = "Перейменувати колонку"
    override val personalLaneName = "Назва, напр. Сьогодні"
    override val personalLaneMenu = "Меню колонки"
    override val personalRename = "Перейменувати"
    override val personalMoveLeft = "Ліворуч"
    override val personalMoveRight = "Праворуч"
    override val personalDeleteTitle = "Видалити колонку?"
    override val personalSave = "Зберегти"
    override val personalLaneRefused = "Така колонка вже є."
    override val personalLaneNameInvalid = "Введіть назву довжиною до 40 символів."
    override val personalLaneGone = "Цієї колонки більше немає."
    override val personalCardNotYours = "Картка вже не ваша або вже виконана."
    override val personalLaneLabel = "Моя колонка"
    override fun deletePersonalLaneText(name: String, cards: Int, first: String): String = when (cards) {
        0 -> "Колонку «$name» буде видалено."
        else -> "Колонку «$name» буде видалено. " + ukrainianPlural(
            cards,
            "Її $cards картка переходить у кінець «$first».",
            "Її $cards картки переходять у кінець «$first».",
            "Її $cards карток переходять у кінець «$first».",
        )
    }

    override val noWebGl = "Цей браузер не надає WebGL2 (апаратне прискорення вимкнено або WebGL деактивовано). " +
        "Дошці Kanban потрібен WebGL2."

    override val dropDone = "Виконано"
    override val dropAssign = "Призначити"
    override val undo = "Скасувати"

    override val dialogNew = "Нова картка"
    override val dialogEdit = "Редагувати картку"
    override val fieldText = "Текст (перший рядок – заголовок)"
    override val fieldDue = "Термін"
    override val dueMode = "Термін через"
    override val dueModeDays = "Дні"
    override val dueModeDate = "Дата"
    override val fieldDueDaysHint = "від 0 до 365"
    override val fieldDueDateHint = "ДД.ММ.РРРР"
    override val fieldDueEmpty = "порожньо = стандартний термін через 7 днів"
    override val priorityHigh = "Високий пріоритет"
    override val parked = "Не терміново"
    override val fieldPerson = "Для"
    override val create = "Створити"
    override val close = "Закрити"
    override val cancel = "Скасувати"
    override val savePending = "Зберігається …"
    override val saveDone = "Збережено"
    override val saveFailed = "Не збережено"
    override val delete = "Видалити"
    override val deleteConfirmTitle = "Видалити картку?"
    override val deleteConfirmText = "Картку буде видалено остаточно. Лише для карток, створених помилково – " +
        "виконану роботу перетягніть на «Виконано»."
    override val createdBy = "Автор:"
    override val editText = "Редагувати текст"
    override val formatUndo = "Скасувати"
    override val formatRedo = "Повторити"
    override val formatBold = "Жирний"
    override val formatItalic = "Курсив"
    override val formatList = "Список"
    override val formatCheckbox = "Прапорець"
    override val formatLink = "Посилання"
    override val formatHighlight = "Виділити"
    override val formatIcon = "Значок"
    override val formatPreview = "Попередній перегляд"
    override val createdAt = "·"

    override val pickerTitle = "Призначити"
    override val pickerSearch = "Пошук імені"
    override val pickerEmpty = "Нікого не знайдено"
    override val pickerLoading = "Люди завантажуються …"

    override val noticeDone = "Виконано:"
    override val noticeNotFound = "Цієї картки більше немає."
    override val noticeAlreadyDone = "Картку вже виконано."
    override val noticeBoardNotEmpty = "На дошці тепер є відкриті картки, тож вона залишається."
    override val noticeAlreadyOpen = "Картку вже знову відкрито."
    override val noticeUnreachable = "Сервер недоступний – спробуйте ще раз за хвилину."
    override val noticeInvalid = "Неправильне введення:"
    override val noticeFailed = "Помилка"

    override fun highlight(color: HighlightColor): String = "Виділити " + when (color) {
        HighlightColor.RED -> "червоним"
        HighlightColor.ORANGE -> "помаранчевим"
        HighlightColor.YELLOW -> "жовтим"
        HighlightColor.GREEN -> "зеленим"
        HighlightColor.BLUE -> "синім"
        HighlightColor.PURPLE -> "фіолетовим"
        HighlightColor.BROWN -> "коричневим"
        HighlightColor.GREY -> "сірим"
    }

    override fun unreadCount(count: Int): String = "Непрочитані картки: $count"
    override fun due(days: Int): String = when {
        days > 0 -> "ще $days дн."
        days == 0 -> "термін сьогодні"
        else -> "${-days} дн. прострочено"
    }
    override fun checklist(done: Int, total: Int): String = "Виконано $done з $total"
    override fun outdated(since: String?): String =
        if (since == null) "З’єднання перервано" else "З’єднання перервано – стан на $since"
    override fun moreCards(count: Int): String = "+$count ще"
    override fun mineOnBoard(count: Int): String =
        "$count " + ukrainianPlural(count, one = "ваша", few = "ваші", many = "ваших")
    override fun seasonWindow(from: String, to: String): String = "Календар: $from – $to"
    override fun seasonDateTaken(date: String, season: String): String = "$date уже належить до сезону «$season»."
    override val adminTitle = "Адміністрування"
    override val testMail = "Тестовий лист …"
    override val reloadPeople = "Перезавантажити людей і ролі"
    override val testMailTitle = "Тестовий лист"
    override val testMailHint = "Надсилає тестовий лист через поштовий сервер сповіщень, щоб перевірити його."
    override val testMailAddress = "Адреса"
    override val testMailSend = "Надіслати"
    override val testMailNoSmtpHost = "Пошта недоступна: KANBAN_SMTP_HOST не задано."
    override val testMailOpenMode = "Без входу (відкритий режим) листів немає."
    override val testMailInvalidAddress = "Введіть рівно одну адресу електронної пошти."
    override val notAdmin = "Це можуть робити лише адміністратори."
    override fun testMailSent(to: String): String = "Тестовий лист надіслано на $to."
    override fun reloadPeopleDone(count: Int): String = "Людей і ролі перезавантажено (осіб: $count)."
    override fun testMailServerError(message: String): String = "Поштовий сервер не прийняв тестовий лист: $message"

    override val languageTitle = "Мова"
    override val languageSystem = "Система"
    override fun signInRejected(error: String): String = "Вхід відхилено ($error)"
    override val signInUnreachable = "Служба входу недоступна"
    override val doneCards = "Виконані картки"
    override val doneLoading = "Завантаження виконаних карток …"
    override val doneEmpty = "Виконаних карток не знайдено."
    override val loadMore = "Завантажити ще"
    override val reopen = "Відкрити знову"
    override val noticeReopened = "Знову відкрито:"
    override val toBoard = "До дошки"
    override val allBoards = "Усі дошки"
    override val allPeople = "Усі"
    override val filterAssignee = "Виконано в"
    override val search = "Пошук"
    override val dateFrom = "Від"
    override val dateTo = "До"
    override val dateRangeInvalid = "«Від» пізніше за «До»"
    override val filters = "Фільтри"
    override val doneBy = "Виконав(ла)"
    override val back = "Назад"
    override fun doneCount(count: Int): String =
        "$count " + ukrainianPlural(count, "виконана картка", "виконані картки", "виконаних карток")
    override fun doneEntry(assignee: String, creator: String, day: String): String =
        "у $assignee · від $creator · виконано $day"
    override fun seasonName(season: Season): String = when (season) {
        Season.VALENTINE -> "День святого Валентина"
        Season.CARNIVAL -> "Карнавал"
        Season.EASTER -> "Великдень"
        Season.HALLOWEEN -> "Гелловін"
        Season.CHRISTMAS -> "Різдво"
        Season.NEW_YEAR -> "Новий рік"
    }
    override val dates: DateTexts = DateTextsUk
}

/**
 * The Ukrainian plural form for [count]: [one] for 1, 21, 31 … (not 11), [few] for 2–4, 22–24 … (not 12–14), [many]
 * for the rest.
 */
fun ukrainianPlural(count: Int, one: String, few: String, many: String): String {
    val lastTwo = count % 100
    val last = count % 10
    return when {
        last == 1 && lastTwo != 11 -> one
        last in 2..4 && lastTwo !in 12..14 -> few
        else -> many
    }
}
