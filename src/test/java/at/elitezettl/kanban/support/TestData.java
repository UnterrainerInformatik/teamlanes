package at.elitezettl.kanban.support;

import at.elitezettl.kanban.access.Access;
import at.elitezettl.kanban.board.BoardAccessRepository;
import at.elitezettl.kanban.board.BoardMembers;
import at.elitezettl.kanban.board.BoardRepository;
import at.elitezettl.kanban.board.DefaultBoard;
import at.elitezettl.kanban.card.CardRepository;
import at.elitezettl.kanban.lane.LaneRepository;
import at.elitezettl.kanban.lane.LaneSync;
import at.elitezettl.kanban.lane.PeopleService;
import at.elitezettl.kanban.lane.PersonRequest;
import at.elitezettl.kanban.notification.NotificationPendingRepository;
import at.elitezettl.kanban.notification.NotificationSettingRepository;
import at.elitezettl.kanban.personal.PersonalLaneRepository;
import at.elitezettl.kanban.season.SeasonDateRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Puts the database back to three lanes, no cards, only the default board, no protected boards (and no role holders), no personal lanes, no extra season dates, no notification switches
 * and no pending notifications, with a working mail transport and an empty mock mailbox: synced from the fake realm in Keycloak
 * mode, added as people of the app ({@link #GEORG}, {@link #SINA}, {@link #ANNA}) in open mode.
 */
@ApplicationScoped
public class TestData {

    /** User names of the people in open mode. */
    public static final String GEORG = "georg-huber";
    public static final String SINA = "sina-muster";
    public static final String ANNA = "anna-berger";

    @Inject
    Access access;

    @Inject
    PeopleService people;

    @Inject
    CardRepository cards;

    @Inject
    BoardRepository boards;

    @Inject
    BoardAccessRepository boardAccess;

    @Inject
    DefaultBoard defaultBoard;

    @Inject
    BoardMembers boardMembers;

    @Inject
    LaneRepository lanes;

    @Inject
    LaneSync laneSync;

    @Inject
    SeasonDateRepository seasonDates;

    @Inject
    PersonalLaneRepository personalLanes;

    @Inject
    FakeKeycloakUsers keycloak;

    @Inject
    FakeMergeDomains mergeDomains;

    @Inject
    MutableClock clock;

    @Inject
    NotificationPendingRepository pendingNotifications;

    @Inject
    NotificationSettingRepository notificationSettings;

    @Inject
    FlakyMailTransport mailTransport;

    public void reset() {
        clock.reset();
        mailTransport.reset();
        clear();
        boardMembers.clear();
        keycloak.reset();
        mergeDomains.reset();
        if (access.isOpen()) {
            for (String name : new String[] { "Georg Huber", "Sina Muster", "Anna Berger" }) {
                people.add(new PersonRequest(name, null));
            }
        } else {
            laneSync.sync();
        }
    }

    @Transactional
    void clear() {
        cards.deleteAll();
        boards.deleteAll();
        boardAccess.deleteAll();
        boards.ensure(defaultBoard.name(), BoardRepository.SYSTEM);
        personalLanes.deleteAll();
        seasonDates.deleteAll();
        pendingNotifications.deleteAll();
        notificationSettings.deleteAll();
        lanes.update("mergedInto = null");
        lanes.deleteAll();
    }
}
