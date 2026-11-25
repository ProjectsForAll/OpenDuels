package gg.drak.openduels.arena;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.generator.ChunkGenerator;

/** Empty void worlds for arenas: the instance world match copies live in and the arena edit world. */
public final class VoidWorlds {
    private VoidWorlds() {
    }

    /** Loads or creates the void world {@code name} and configures it with {@link #configure}. */
    public static World create(String name) {
        World created = new WorldCreator(name)
                .generator(new VoidGenerator())
                .environment(World.Environment.NORMAL)
                .type(WorldType.FLAT)
                .generateStructures(false)
                .createWorld();
        if (created == null) {
            throw new IllegalStateException("The server did not create world " + name);
        }
        configure(created);
        return created;
    }

    /**
     * Arenas used to stand in the survival world, so void worlds take that world's difficulty
     * and gamerules. Time, weather and mob spawning are switched off; nothing else happens there.
     */
    private static void configure(World target) {
        World main = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (main != null && main != target) {
            target.setDifficulty(main.getDifficulty());
            for (GameRule<?> rule : Registry.GAME_RULE) {
                try {
                    copy(main, target, rule);
                } catch (RuntimeException ignored) {
                    // A rule this world cannot take (a disabled feature) keeps its default.
                }
            }
        }
        target.setTime(6000L);
        target.setStorm(false);
        target.setThundering(false);
        target.setGameRule(GameRules.ADVANCE_TIME, false);
        target.setGameRule(GameRules.ADVANCE_WEATHER, false);
        target.setGameRule(GameRules.SPAWN_MOBS, false);
        target.setGameRule(GameRules.SPAWN_MONSTERS, false);
        target.setGameRule(GameRules.SPAWN_PATROLS, false);
        target.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        target.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        target.setGameRule(GameRules.SPAWN_WARDENS, false);
        target.setSpawnLocation(0, 200, 0);
    }

    private static <T> void copy(World from, World to, GameRule<T> rule) {
        T value = from.getGameRuleValue(rule);
        if (value != null) {
            to.setGameRule(rule, value);
        }
    }

    /** Generates nothing: every chunk is empty air. */
    private static final class VoidGenerator extends ChunkGenerator {
        @Override
        public boolean shouldGenerateNoise() {
            return false;
        }

        @Override
        public boolean shouldGenerateSurface() {
            return false;
        }

        @Override
        public boolean shouldGenerateCaves() {
            return false;
        }

        @Override
        public boolean shouldGenerateDecorations() {
            return false;
        }

        @Override
        public boolean shouldGenerateMobs() {
            return false;
        }

        @Override
        public boolean shouldGenerateStructures() {
            return false;
        }
    }
}
