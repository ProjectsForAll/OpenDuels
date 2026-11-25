package gg.drak.openduels.storage;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.Sorts;
import gg.drak.openduels.config.MainConfig;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.kit.SettingsPreset;
import gg.drak.openduels.mode.Rules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bson.Document;
import org.bson.conversions.Bson;

/** MongoDB: one document per stats row, layout and custom kit, keyed by a composite {@code _id}. */
public final class MongoStorage implements Storage {
    private final MainConfig config;
    private MongoClient client;
    private MongoCollection<Document> stats;
    private MongoCollection<Document> layouts;
    private MongoCollection<Document> customKits;
    private MongoCollection<Document> presets;

    public MongoStorage(MainConfig config) {
        this.config = config;
    }

    @Override
    public void init() {
        client = MongoClients.create(config.mongoUri());
        MongoDatabase database = client.getDatabase(config.mongoDatabase());
        String prefix = config.tablePrefix();
        stats = database.getCollection(prefix + "stats");
        layouts = database.getCollection(prefix + "layouts");
        customKits = database.getCollection(prefix + "custom_kits");
        presets = database.getCollection(prefix + "setting_presets");
        // Fails fast on a bad URI or unreachable server rather than at the first player join.
        stats.createIndex(Indexes.ascending("uuid"));
        stats.createIndex(Indexes.ascending("mode", "wins"));
        layouts.createIndex(Indexes.ascending("uuid"));
        customKits.createIndex(Indexes.ascending("uuid"));
        presets.createIndex(Indexes.ascending("uuid", "kit"));
    }

    @Override
    public void close() {
        if (client != null) {
            client.close();
        }
    }

    private static String id(UUID uuid, Object key) {
        return uuid + ":" + key;
    }

    // ---- stats --------------------------------------------------------------------------

    @Override
    public Map<String, PlayerStats> loadStats(UUID uuid, int defaultElo) {
        Map<String, PlayerStats> out = new HashMap<>();
        for (Document doc : stats.find(Filters.eq("uuid", uuid.toString()))) {
            PlayerStats row = new PlayerStats(uuid, doc.getString("mode"), doc.getString("name"), doc.getInteger("elo", defaultElo));
            row.setWins(doc.getInteger("wins", 0));
            row.setLosses(doc.getInteger("losses", 0));
            row.setKills(doc.getInteger("kills", 0));
            row.setDeaths(doc.getInteger("deaths", 0));
            row.setStreak(doc.getInteger("streak", 0));
            row.setBestStreak(doc.getInteger("best_streak", 0));
            row.setRankedPlayed(doc.getInteger("ranked_played", 0));
            out.put(row.getMode(), row);
        }
        return out;
    }

    @Override
    public void saveStats(PlayerStats row) {
        Document doc = new Document("_id", id(row.getUuid(), row.getMode()))
                .append("uuid", row.getUuid().toString())
                .append("mode", row.getMode())
                .append("name", row.getName())
                .append("name_lower", row.getName().toLowerCase(java.util.Locale.ROOT))
                .append("wins", row.getWins())
                .append("losses", row.getLosses())
                .append("kills", row.getKills())
                .append("deaths", row.getDeaths())
                .append("elo", row.getElo())
                .append("streak", row.getStreak())
                .append("best_streak", row.getBestStreak())
                .append("ranked_played", row.getRankedPlayed());
        stats.replaceOne(Filters.eq("_id", doc.getString("_id")), doc, new ReplaceOptions().upsert(true));
    }

    @Override
    public void deleteStats(UUID uuid) {
        stats.deleteMany(Filters.eq("uuid", uuid.toString()));
    }

    @Override
    public UUID findUuid(String name) {
        Document doc = stats.find(Filters.and(
                Filters.eq("name_lower", name.toLowerCase(java.util.Locale.ROOT)),
                Filters.eq("mode", PlayerStats.GLOBAL))).first();
        return doc == null ? null : UUID.fromString(doc.getString("uuid"));
    }

    @Override
    public List<LeaderboardEntry> top(String mode, StatType stat, int limit) {
        Bson filter = stat == StatType.ELO
                ? Filters.and(Filters.eq("mode", mode), Filters.gt("ranked_played", 0))
                : Filters.and(Filters.eq("mode", mode), Filters.gt(stat.getColumn(), 0));
        List<LeaderboardEntry> out = new ArrayList<>();
        for (Document doc : stats.find(filter).sort(Sorts.orderBy(Sorts.descending(stat.getColumn()), Sorts.ascending("name"))).limit(limit)) {
            out.add(new LeaderboardEntry(UUID.fromString(doc.getString("uuid")), doc.getString("name"), doc.getInteger(stat.getColumn(), 0)));
        }
        return out;
    }

    // ---- layouts ------------------------------------------------------------------------

    @Override
    public Map<String, Layout> loadLayouts(UUID uuid) {
        Map<String, Layout> out = new HashMap<>();
        for (Document doc : layouts.find(Filters.eq("uuid", uuid.toString()))) {
            Layout layout = Layout.parse(doc.getString("layout"), doc.getString("fingerprint"));
            if (layout != null) {
                out.put(doc.getString("mode"), layout);
            }
        }
        return out;
    }

    @Override
    public void saveLayout(UUID uuid, String mode, Layout layout) {
        Document doc = new Document("_id", id(uuid, mode))
                .append("uuid", uuid.toString())
                .append("mode", mode)
                .append("fingerprint", layout.getFingerprint())
                .append("layout", layout.serialize());
        layouts.replaceOne(Filters.eq("_id", doc.getString("_id")), doc, new ReplaceOptions().upsert(true));
    }

    @Override
    public void deleteLayout(UUID uuid, String mode) {
        layouts.deleteOne(Filters.eq("_id", id(uuid, mode)));
    }

    // ---- custom kits --------------------------------------------------------------------

    @Override
    public List<CustomKit> loadCustomKits(UUID uuid) {
        List<CustomKit> out = new ArrayList<>();
        for (Document doc : customKits.find(Filters.eq("uuid", uuid.toString())).sort(Sorts.ascending("slot"))) {
            Kit kit = Kit.fromBase64(doc.getString("kit"));
            Rules rules = CustomKit.readRules(doc.getString("rules"), doc.getString("effects"));
            out.add(new CustomKit(uuid, doc.getInteger("slot", 1), doc.getString("name"), kit, rules,
                    CustomKit.readIcon(doc.getString("icon"))));
        }
        return out;
    }

    @Override
    public void saveCustomKit(CustomKit kit) {
        Document doc = new Document("_id", id(kit.getOwner(), kit.getSlot()))
                .append("uuid", kit.getOwner().toString())
                .append("slot", kit.getSlot())
                .append("name", kit.getName())
                .append("kit", kit.getKit().toBase64())
                .append("rules", kit.getRules().serialize())
                .append("effects", CustomKit.writeEffects(kit.getRules().getStartEffects()))
                .append("icon", kit.getIcon() == null ? null : kit.getIcon().name());
        customKits.replaceOne(Filters.eq("_id", doc.getString("_id")), doc, new ReplaceOptions().upsert(true));
    }

    @Override
    public void deleteCustomKit(UUID uuid, int slot) {
        customKits.deleteOne(Filters.eq("_id", id(uuid, slot)));
    }

    // ---- setting presets ----------------------------------------------------------------

    @Override
    public List<SettingsPreset> loadPresets(UUID uuid) {
        List<SettingsPreset> out = new ArrayList<>();
        for (Document doc : presets.find(Filters.eq("uuid", uuid.toString()))) {
            int slot = doc.getInteger("slot", -1);
            if (SettingsPreset.validSlot(slot)) {
                out.add(new SettingsPreset(uuid, doc.getString("kit"), slot, doc.getString("rules"), doc.getString("effects")));
            }
        }
        return out;
    }

    @Override
    public void savePreset(SettingsPreset preset) {
        Document doc = new Document("_id", id(preset.getOwner(), preset.getKit() + ":" + preset.getSlot()))
                .append("uuid", preset.getOwner().toString())
                .append("kit", preset.getKit())
                .append("slot", preset.getSlot())
                .append("rules", preset.getRules())
                .append("effects", preset.getEffects());
        presets.replaceOne(Filters.eq("_id", doc.getString("_id")), doc, new ReplaceOptions().upsert(true));
    }

    @Override
    public void deletePreset(UUID uuid, String kit, int slot) {
        presets.deleteOne(Filters.eq("_id", id(uuid, kit + ":" + slot)));
    }

    @Override
    public void deletePresets(UUID uuid, String kit) {
        presets.deleteMany(Filters.and(Filters.eq("uuid", uuid.toString()), Filters.eq("kit", kit)));
    }
}
