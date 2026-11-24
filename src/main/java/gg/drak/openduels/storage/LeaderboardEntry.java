package gg.drak.openduels.storage;

import java.util.UUID;

@lombok.Value
@lombok.experimental.Accessors(fluent = true)
public final class LeaderboardEntry {
    private final UUID uuid;
    private final String name;
    private final int value;
}
