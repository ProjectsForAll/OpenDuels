package gg.drak.openduels.queue;

import gg.drak.openduels.mode.Mode;
import java.util.UUID;

/** A player waiting in one mode's queue. {@code elo} is their rating in that mode when they joined. */
@lombok.Value
@lombok.experimental.Accessors(fluent = true)
public final class QueueEntry {
    private final UUID player;
    private final Mode mode;
    private final boolean ranked;
    private final long joinedAt;
    private final int elo;

    public int waitedSeconds() {
        return (int) ((System.currentTimeMillis() - joinedAt) / 1000L);
    }
}
