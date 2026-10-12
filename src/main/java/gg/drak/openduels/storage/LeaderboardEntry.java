package gg.drak.openduels.storage;

import java.util.UUID;

public record LeaderboardEntry(UUID uuid, String name, int value) {
}
