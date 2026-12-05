package at.elitezettl.kanban.mcp;

import java.util.Optional;

import at.elitezettl.kanban.access.Access;
import io.quarkiverse.mcp.server.InitialResponseInfo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * The instructions an MCP client receives on {@code initialize}: the rules for LLM use of the board. They are the same
 * for every connection; the user's default board is kept by the LLM tool, not by the server. In open mode a paragraph
 * on the person tools follows.
 */
@ApplicationScoped
public class McpInstructions implements InitialResponseInfo {

    /** The instructions. */
    static final String TEXT = """
            cms-kanban is the team's Kanban board: lane Offen (unassigned work) plus one lane per person. Each card \
            is a piece of work with a text, an optional assignee, a due date (none for a parked card) and a priority \
            (normal, high or parked). Every card belongs to one board (such as cms, elite or elektrik).

            Rules:
            - Call list_lanes before you create or assign a card. It lists every person with the exact username \
            the card tools expect, and today's date and weekday in the board's time zone.
            - Map a spoken name (first name, last name, short form) to an exact username from list_lanes yourself. \
            If the match is not certain (no match, or more than one person fits), ask the user which person is \
            meant before you write anything. Never guess an assignee.
            - "IT", "Helpdesk", "EDV" and "offen" mean lane Offen: leave the assignee out.
            - Keep card texts short. The first line is a short plain title; the following lines hold every fact \
            the assignee needs (who, what, contact). Plain text; a small one-line Markdown subset (bold, italics, \
            lists, checkboxes, links) is allowed.
            - Put a deadline into dueDate as a concrete date (YYYY-MM-DD) computed from today and weekday of \
            list_lanes ("bis Freitag" is the next Friday on or after today), not into the text.
            - Leave dueDate out when the user names no deadline; the server then sets the default deadline.
            - Set priority high only when the user calls the work urgent or important ("dringend", "wichtig", \
            "sofort").
            - Set priority parked, without dueDate, for work that is not urgent: the user says \
            it just lies around or has no date ("liegt noch rum", "irgendwann", "ohne Termin"). A parked card has \
            no deadline and stands at the bottom of its lane.
            - Write the steps or items of a card as checkboxes ("- [ ] step", one per line), above all on a parked \
            card: the board shows the card's progress from its ticked checkboxes.
            - Otherwise leave priority out.
            - Every new card needs a board. Pass the board the user names; otherwise pass the user's default \
            board. The default board is the user's own setting in this LLM tool: keep it in your memory, the \
            project instructions or your instruction file (such as CLAUDE.md), not on the server.
            - If you do not know the user's default board, or it is unclear which board is meant, ask the user \
            before you create the card, and suggest saving the answer as the default board in your memory or \
            instructions.
            - When the user asks to change the default board ("stell mein Standard-Board auf elite"), change that \
            note in your memory or instructions; there is no tool for it.
            - list_lanes lists every board, also boards without open cards. Before you use a board it does not \
            list, confirm the name with the user: a new name starts a new, empty board. The board of a card cannot \
            be changed later.
            - A board can be protected by a role: only people who hold the role see it. A board or card the user \
            may not see is answered like one that does not exist (not listed, "not found"). Then do not guess \
            another board; ask the user. set_board_access protects a board, also one with cards: cards of people \
            without the role stay assigned to them but become invisible to them.
            - Use finish_card when work is done. delete_card is only for cards created by mistake.
            - Every person also has a personal board: their own lanes (such as Eingang, In Arbeit, Wartet) with \
            the open cards assigned to them. "My lanes" or a personal lane name such as "Wartet" refers to it: read \
            it with get_my_board and move a card there with place_my_card. The personal board never changes the \
            team board (lane, position, board of the card stay).
            - For questions about finished work ("was hat Sina letzte Woche erledigt?") use list_done_cards; \
            reopen_card brings a done card back onto the board.
            - Only administrators may change season dates (set_season_extra_dates). If the tool says the user is \
            not one, tell them to ask an administrator; do not retry.
            - When a tool returns an error, read the message, fix the arguments or ask the user, and try again.
            """;

    /** Added in open mode, where the people are kept in the app. */
    static final String OPEN_MODE_TEXT = """

            This board runs without sign-in: the people are kept on the board itself.
            - When the user names a person who is not in list_lanes, ask whether to add them. After a yes, call \
            add_person with the full name and use the username it returns as assignee.
            - rename_person changes a name; remove_person removes a person (ask first). Never add or remove people \
            on your own.
            """;

    @Inject
    Access access;

    @Override
    public Optional<String> instructions(String serverName) {
        return Optional.of(access.isOpen() ? TEXT + OPEN_MODE_TEXT : TEXT);
    }
}
