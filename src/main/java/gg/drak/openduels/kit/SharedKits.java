package gg.drak.openduels.kit;

import gg.drak.openduels.mode.Rules;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import lombok.experimental.UtilityClass;

/**
 * Short-lived share codes for custom kits, as in PeakPVP Practice: sharing a kit gives a
 * six-character code that anyone can import for five minutes. Codes live in memory only.
 */
@UtilityClass
public class SharedKits {
    private static final long EXPIRY_MILLIS = 5 * 60 * 1000L;
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final Map<String, Entry> CODES = new ConcurrentHashMap<>();

    /** Stores a copy of {@code kit} and returns its code. */
    public static String share(CustomKit kit) {
        cleanup();
        String code;
        do {
            StringBuilder out = new StringBuilder(6);
            ThreadLocalRandom random = ThreadLocalRandom.current();
            for (int i = 0; i < 6; i++) {
                out.append(CHARS.charAt(random.nextInt(CHARS.length())));
            }
            code = out.toString();
        } while (CODES.containsKey(code));
        CODES.put(code, new Entry(kit.copy(), System.currentTimeMillis() + EXPIRY_MILLIS));
        return code;
    }

    /** A new kit for {@code owner}'s {@code slot} made from a shared kit, or null when the code is unknown or expired. */
    public static CustomKit redeem(String code, UUID owner, int slot) {
        cleanup();
        Entry entry = CODES.get(code.trim().toUpperCase(Locale.ROOT));
        if (entry == null) {
            return null;
        }
        CustomKit shared = entry.kit;
        return new CustomKit(owner, slot, "Imported Kit #" + slot, shared.getKit(),
                new Rules(shared.getRules()), shared.getIcon());
    }

    private static void cleanup() {
        long now = System.currentTimeMillis();
        CODES.values().removeIf(entry -> entry.expiresAt < now);
    }

    private static final class Entry {
        private final CustomKit kit;
        private final long expiresAt;

        private Entry(CustomKit kit, long expiresAt) {
            this.kit = kit;
            this.expiresAt = expiresAt;
        }
    }
}
