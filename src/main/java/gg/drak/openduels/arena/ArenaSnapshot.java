package gg.drak.openduels.arena;

import gg.drak.openduels.util.Tasks;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/**
 * Every block of an arena region as it was when the admin saved it: a palette of block
 * states and one palette index per block, in x, then z, then y order.
 *
 * <p>After each match the region is compared against the snapshot and only changed blocks
 * are set, spread over ticks. That catches every kind of change (explosions, fluids, fire,
 * pistons) without tracking individual events.
 */
public final class ArenaSnapshot {
    private static final int FORMAT = 1;

    @Getter
    private final int sizeX;
    @Getter
    private final int sizeY;
    @Getter
    private final int sizeZ;
    private final List<BlockData> palette;
    private final int[] blocks;

    private ArenaSnapshot(int sizeX, int sizeY, int sizeZ, List<BlockData> palette, int[] blocks) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.palette = palette;
        this.blocks = blocks;
    }

    public int size() {
        return blocks.length;
    }

    /** Reads the region's blocks. Main thread only. */
    public static ArenaSnapshot capture(World world, Cuboid region) {
        int sx = region.sizeX();
        int sy = region.sizeY();
        int sz = region.sizeZ();
        List<BlockData> palette = new ArrayList<>();
        Map<String, Integer> indexes = new HashMap<>();
        int[] blocks = new int[sx * sy * sz];
        int i = 0;
        for (int y = 0; y < sy; y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    BlockData data = world.getBlockAt(region.minX() + x, region.minY() + y, region.minZ() + z).getBlockData();
                    String key = data.getAsString();
                    Integer index = indexes.get(key);
                    if (index == null) {
                        index = palette.size();
                        palette.add(data);
                        indexes.put(key, index);
                    }
                    blocks[i++] = index;
                }
            }
        }
        return new ArenaSnapshot(sx, sy, sz, palette, blocks);
    }

    public void save(File file) throws IOException {
        file.getParentFile().mkdirs();
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                new GZIPOutputStream(Files.newOutputStream(file.toPath()))))) {
            out.writeInt(FORMAT);
            out.writeInt(sizeX);
            out.writeInt(sizeY);
            out.writeInt(sizeZ);
            out.writeInt(palette.size());
            for (BlockData data : palette) {
                out.writeUTF(data.getAsString());
            }
            for (int block : blocks) {
                out.writeInt(block);
            }
        }
    }

    /** Loads a saved snapshot. Block states this server cannot parse load as air. */
    public static ArenaSnapshot load(File file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(Files.newInputStream(file.toPath()))))) {
            int format = in.readInt();
            if (format != FORMAT) {
                throw new IOException("Unknown snapshot format " + format);
            }
            int sx = in.readInt();
            int sy = in.readInt();
            int sz = in.readInt();
            int count = in.readInt();
            List<BlockData> palette = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                String text = in.readUTF();
                BlockData data;
                try {
                    data = Bukkit.createBlockData(text);
                } catch (IllegalArgumentException exception) {
                    data = Material.AIR.createBlockData();
                }
                palette.add(data);
            }
            int[] blocks = new int[sx * sy * sz];
            for (int i = 0; i < blocks.length; i++) {
                blocks[i] = in.readInt();
            }
            return new ArenaSnapshot(sx, sy, sz, palette, blocks);
        }
    }

    /** Writes every changed block at once. Only for plugin shutdown, when no later tick will run. */
    public void pasteNow(World world, int originX, int originY, int originZ) {
        for (int i = 0; i < blocks.length; i++) {
            int x = i % sizeX;
            int z = (i / sizeX) % sizeZ;
            int y = i / (sizeX * sizeZ);
            Block block = world.getBlockAt(originX + x, originY + y, originZ + z);
            BlockData wanted = palette.get(blocks[i]);
            if (!block.getBlockData().equals(wanted)) {
                block.setBlockData(wanted, false);
            }
        }
    }

    /**
     * Writes the snapshot into the world with its minimum corner at the given origin,
     * touching only blocks that differ, {@code perTick} blocks per tick. Runs {@code done}
     * on the main thread when finished.
     */
    public MyScheduledTask paste(World world, int originX, int originY, int originZ, int perTick, Runnable done) {
        int budget = Math.max(1000, perTick);
        int[] cursor = {0};
        MyScheduledTask[] task = new MyScheduledTask[1];
        task[0] = Tasks.timer(() -> {
            int end = Math.min(blocks.length, cursor[0] + budget);
            for (int i = cursor[0]; i < end; i++) {
                int x = i % sizeX;
                int z = (i / sizeX) % sizeZ;
                int y = i / (sizeX * sizeZ);
                Block block = world.getBlockAt(originX + x, originY + y, originZ + z);
                BlockData wanted = palette.get(blocks[i]);
                if (!block.getBlockData().equals(wanted)) {
                    block.setBlockData(wanted, false);
                }
            }
            cursor[0] = end;
            if (end >= blocks.length) {
                Tasks.cancel(task[0]);
                done.run();
            }
        }, 1L, 1L);
        return task[0];
    }

    /**
     * Sets every block of {@code region} that is not already {@code data}, {@code perTick}
     * blocks per tick. Runs {@code done} on the main thread when finished.
     */
    public static MyScheduledTask fill(World world, Cuboid region, BlockData data, int perTick, Runnable done) {
        int budget = Math.max(1000, perTick);
        int sx = region.sizeX();
        int sz = region.sizeZ();
        long total = region.volume();
        long[] cursor = {0};
        MyScheduledTask[] task = new MyScheduledTask[1];
        task[0] = Tasks.timer(() -> {
            long end = Math.min(total, cursor[0] + budget);
            for (long i = cursor[0]; i < end; i++) {
                int x = (int) (i % sx);
                int z = (int) ((i / sx) % sz);
                int y = (int) (i / ((long) sx * sz));
                Block block = world.getBlockAt(region.minX() + x, region.minY() + y, region.minZ() + z);
                if (!block.getBlockData().equals(data)) {
                    block.setBlockData(data, false);
                }
            }
            cursor[0] = end;
            if (end >= total) {
                Tasks.cancel(task[0]);
                done.run();
            }
        }, 1L, 1L);
        return task[0];
    }
}
