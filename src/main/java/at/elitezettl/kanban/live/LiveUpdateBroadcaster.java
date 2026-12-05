package at.elitezettl.kanban.live;

import java.time.Clock;
import java.util.HashMap;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import at.elitezettl.kanban.board.BoardAccess;
import at.elitezettl.kanban.board.BoardService;
import at.elitezettl.kanban.board.BoardVisibility;
import at.elitezettl.kanban.card.ReadMarked;
import at.elitezettl.kanban.personal.PersonalBoardService;
import io.quarkus.scheduler.Scheduled;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
import jakarta.ws.rs.sse.SseEventSink;

/**
 * Holds the open board streams and sends them their board view after every committed change: each stream the view of
 * its board for the user who opened it, since own lane and {@code unread} depend on the user. A change to any card
 * reaches every stream, because the card is visible on other boards too. A read mark ({@link ReadMarked}) sends a
 * fresh view to that user's streams only. Personal board streams are held alongside: they get the user's personal
 * board after every card change and after a change of that user's personal board ({@link PersonalBoardChanged}).
 * Every view applies the board access of the client roles its stream was opened with (fixed for the stream's life,
 * which ends with the token). A team board stream whose board was protected meanwhile with a role the user does not
 * hold is closed instead, so the client's reconnect is answered like a board that does not exist.
 * <p>
 * All sending happens on one thread, so the snapshot sent on connect, the coalesced snapshots and the keepalives
 * reach each stream in the order they were produced, and the last snapshot after a burst always shows the latest
 * state. This class is the seam for a message bus should a second backend instance ever be needed.
 */
@ApplicationScoped
public class LiveUpdateBroadcaster {

    public static final String SNAPSHOT_EVENT = "snapshot";

    private static final Logger LOG = Logger.getLogger(LiveUpdateBroadcaster.class);

    /**
     * What a snapshot depends on; streams with the same view share one rendered snapshot per flush. A personal view
     * has the board filter in {@code board} (or {@code null}). {@code roles} are the client roles of the token the
     * stream was opened with.
     */
    private record View(String username, Set<String> roles, String board, boolean kiosk, boolean personal) {

        View {
            roles = Set.copyOf(roles);
        }
    }

    private record Stream(SseEventSink sink, Sse sse, View view, long expiresAtEpochSecond) {
    }

    private final Set<Stream> streams = ConcurrentHashMap.newKeySet();

    /** Guards {@link #flushScheduled}, {@link #pendingAll} and {@link #pendingUsers}. */
    private final Object pendingLock = new Object();
    private boolean flushScheduled;
    /** Every stream needs a new board; covers {@link #pendingUsers}. */
    private boolean pendingAll;
    /** Users whose streams need a new board. */
    private final Set<String> pendingUsers = new HashSet<>();
    private ScheduledExecutorService sender;

    @Inject
    BoardService board;

    @Inject
    PersonalBoardService personalBoard;

    @Inject
    BoardAccess boardAccess;

    @Inject
    ObjectMapper mapper;

    @Inject
    Clock clock;

    @ConfigProperty(name = "kanban.sse.coalesce-millis")
    long coalesceMillis;

    @PostConstruct
    void start() {
        sender = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "board-events");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    void stop() {
        sender.shutdownNow();
        streams.forEach(stream -> stream.sink().close());
        streams.clear();
    }

    /**
     * Sends the current view of a board to a new stream and keeps it open until it fails or its token expires.
     *
     * @param username             the user the stream was opened by (main account); its views are computed for them
     * @param roles                the client roles of the token the stream was opened with
     * @param board                a valid board name the user may see
     * @param kiosk                the wall screen's view, without the user's own lane
     * @param expiresAtEpochSecond expiry of the token the stream was opened with; 0 when unknown
     */
    public void register(SseEventSink sink, Sse sse, String username, Collection<String> roles, String board,
            boolean kiosk, long expiresAtEpochSecond) {
        register(sink, sse, new View(username, Set.copyOf(roles), board, kiosk, false), expiresAtEpochSecond);
    }

    /**
     * Sends the personal board of {@code owner} to a new stream and keeps it open like a board stream. The caller
     * creates the owner's lanes first, if needed.
     *
     * @param owner main-account user name of the person, never {@code null}
     * @param roles the client roles of the token the stream was opened with
     * @param board a valid board name to limit the cards to, or {@code null}
     */
    public void registerPersonal(SseEventSink sink, Sse sse, String owner, Collection<String> roles, String board,
            long expiresAtEpochSecond) {
        register(sink, sse, new View(owner, Set.copyOf(roles), board, false, true), expiresAtEpochSecond);
    }

    private void register(SseEventSink sink, Sse sse, View view, long expiresAtEpochSecond) {
        sender.execute(() -> {
            Stream stream = new Stream(sink, sse, view, expiresAtEpochSecond);
            try {
                String json = snapshotJson(stream.view());
                streams.add(stream);
                send(stream, snapshotEvent(sse, json));
            } catch (RuntimeException e) {
                LOG.error("Could not send the board to a new stream", e);
                sink.close();
            }
        });
    }

    /** Number of open streams. */
    public int streamCount() {
        return streams.size();
    }

    void onBoardChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) BoardChanged event) {
        LOG.debugf("Board changed: %s", event.reason());
        synchronized (pendingLock) {
            pendingAll = true;
            scheduleFlush();
        }
    }

    void onPersonalBoardChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) PersonalBoardChanged event) {
        LOG.debugf("Personal board of %s changed", event.owner());
        synchronized (pendingLock) {
            pendingUsers.add(event.owner());
            scheduleFlush();
        }
    }

    void onReadMarked(@Observes(during = TransactionPhase.AFTER_SUCCESS) ReadMarked event) {
        LOG.debugf("Read mark by %s", event.username());
        synchronized (pendingLock) {
            pendingUsers.add(event.username());
            scheduleFlush();
        }
    }

    /** Coalesces everything pending into one flush {@code coalesceMillis} from the first event. */
    private void scheduleFlush() {
        if (!flushScheduled) {
            flushScheduled = true;
            sender.schedule(this::flush, coalesceMillis, TimeUnit.MILLISECONDS);
        }
    }

    @Scheduled(identity = "board-events-keepalive", every = "{kanban.sse.keepalive-interval}")
    void keepalive() {
        sender.execute(() -> {
            long now = clock.instant().getEpochSecond();
            for (Stream stream : streams) {
                if (stream.expiresAtEpochSecond() > 0 && now >= stream.expiresAtEpochSecond()) {
                    close(stream);
                } else {
                    send(stream, stream.sse().newEventBuilder().comment("keepalive").build());
                }
            }
        });
    }

    private void flush() {
        boolean all;
        Set<String> users;
        synchronized (pendingLock) {
            flushScheduled = false;
            all = pendingAll;
            users = new HashSet<>(pendingUsers);
            pendingAll = false;
            pendingUsers.clear();
        }
        Map<View, String> jsonByView = new HashMap<>();
        for (Stream stream : streams) {
            if (!all && !users.contains(stream.view().username())) {
                continue;
            }
            try {
                String json = jsonByView.computeIfAbsent(stream.view(), this::snapshotJson);
                if (json == null) {
                    // The board was protected meanwhile with a role the user does not hold: like a board that does
                    // not exist, so the client's reconnect gets a 404
                    close(stream);
                    continue;
                }
                send(stream, snapshotEvent(stream.sse(), json));
            } catch (RuntimeException e) {
                LOG.error("Could not send the board to an open stream", e);
            }
        }
    }

    /** The snapshot of {@code view} as JSON, {@code null} for a team board the user may no longer see. */
    private String snapshotJson(View view) {
        BoardVisibility visibility = boardAccess.forRoles(view.roles());
        if (!view.personal() && !visibility.canSee(view.board())) {
            return null;
        }
        try {
            return mapper.writeValueAsString(view.personal()
                    ? personalBoard.streamSnapshot(view.username(), view.board(), visibility)
                    : board.snapshot(view.username(), view.board(), view.kiosk(), visibility));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static OutboundSseEvent snapshotEvent(Sse sse, String json) {
        return sse.newEventBuilder().name(SNAPSHOT_EVENT).mediaType(MediaType.TEXT_PLAIN_TYPE).data(json).build();
    }

    private void send(Stream stream, OutboundSseEvent event) {
        if (stream.sink().isClosed()) {
            streams.remove(stream);
            return;
        }
        stream.sink().send(event).whenComplete((ignored, error) -> {
            if (error != null) {
                LOG.debugf("Stream gone: %s", error.getMessage());
                close(stream);
            }
        });
    }

    private void close(Stream stream) {
        streams.remove(stream);
        try {
            stream.sink().close();
        } catch (RuntimeException e) {
            LOG.debugf("Closing a stream failed: %s", e.getMessage());
        }
    }
}
