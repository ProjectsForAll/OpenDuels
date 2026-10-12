package gg.drak.openduels.queue;

import gg.drak.openduels.mode.Mode;
import java.util.UUID;

/** A player waiting in one mode's queue. {@code elo} is their rating in that mode when they joined. */
public record QueueEntry(UUID player, Mode mode, boolean ranked, long joinedAt, int elo) {
    public int waitedSeconds() {
        return (int) ((System.currentTimeMillis() - joinedAt) / 1000L);
    }
}
