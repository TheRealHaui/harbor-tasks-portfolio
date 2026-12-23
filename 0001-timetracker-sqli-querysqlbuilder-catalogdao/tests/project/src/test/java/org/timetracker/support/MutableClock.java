package org.timetracker.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Clock that tests can move around. */
public class MutableClock extends Clock {

    private final ZoneId zone;
    private Instant now;

    public MutableClock(LocalDateTime start, ZoneId zone) {
        this.zone = zone;
        set(start);
    }

    public void set(LocalDateTime t) {
        this.now = t.atZone(zone).toInstant();
    }

    public void advance(Duration d) {
        this.now = now.plus(d);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Instant instant() {
        return now;
    }
}
