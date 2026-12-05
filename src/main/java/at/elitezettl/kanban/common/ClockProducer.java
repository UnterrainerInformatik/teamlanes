package at.elitezettl.kanban.common;

import java.time.Clock;
import java.time.ZoneId;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * The one source of "now" for ages, days until due and audit fields, replaceable in tests, and the board's time zone
 * that decides which calendar day "today" is.
 */
public class ClockProducer {

    @ConfigProperty(name = "kanban.time-zone", defaultValue = "Europe/Vienna")
    String timeZone;

    @Produces
    @Singleton
    @DefaultBean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Produces
    @Singleton
    ZoneId boardZone() {
        return ZoneId.of(timeZone);
    }
}
