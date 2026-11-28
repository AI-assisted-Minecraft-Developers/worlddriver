package net.magicterra.worlddriver.bot.behavior;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** A block structure to build: its size and the block placed at each cell, read from a Sponge .schem file. */
public final class Schematic {
    /** The NBT key of the block palette, spelled the same in both layouts. */
    private static final String PALETTE = "Palette";

    public final int width;

    public final int height;

    public final int depth;

    public final List<Entry> entries;

    /** Creates a schematic of the given size whose entries are the cells to place. */
    public Schematic(int width, int height, int depth, List<Entry> entries) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.entries = entries;
    }

    /** One cell to place: its offset from the origin and the block id to put there. */
    public static final class Entry {
        public final int dx;

        public final int dy;

        public final int dz;

        public final String blockId;

        /** Creates the entry for the cell at ({@code dx}, {@code dy}, {@code dz}) holding {@code blockId}. */
        public Entry(int dx, int dy, int dz, String blockId) {
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.blockId = blockId;
        }
    }

    /**
     * A schematic given as a palette and {@code [dx, dy, dz, paletteIdx]} rows; air entries are dropped. The caller's
     * contract has already bounded the sizes and indices; these checks only keep a direct Java caller from building a
     * schematic that cannot be placed. {@code maxCells} is the caller's volume cap.
     */
    public static Schematic of(int w, int h, int d, List<String> palette, List<List<Integer>> data, int maxCells) {
        if (w <= 0 || h <= 0 || d <= 0) {
            throw new IllegalArgumentException("w/h/d must be > 0");
        }
        if ((long) w * h * d > maxCells) {
            throw new IllegalArgumentException("schematic too large (max " + maxCells + " blocks)");
        }
        List<Entry> entries = new ArrayList<>();
        for (List<Integer> r : data) {
            if (r.size() != 4) {
                throw new IllegalArgumentException("data entry: [dx,dy,dz,paletteIdx]");
            }
            int pi = r.get(3);
            if (pi < 0 || pi >= palette.size()) {
                throw new IllegalArgumentException("paletteIdx out of range: " + pi);
            }
            String id = palette.get(pi);
            if ("minecraft:air".equals(id)) {
                continue;
            }
            entries.add(new Entry(r.get(0), r.get(1), r.get(2), id));
        }
        // Sort bottom-up so each placement has supporting blocks below it.
        entries.sort((a, b) -> Integer.compare(a.dy, b.dy));
        return new Schematic(w, h, d, entries);
    }

    /**
     * Parse a Sponge {@code .schem} payload (v1/v2/v3) into a Schematic. The format is GZIP'd NBT — try compressed
     * first, fall back to raw. v3 wraps the schematic fields under a top-level {@code "Schematic"} compound; v2 (the
     * WorldEdit default through 2023) puts them at the root. We support both by sniffing for the wrapper.
     *
     * <p>Volume cap: {@code maxCells}, the same cap as the palette form — the bot still has to walk to and place each
     * block. Larger schematics would lock the player in for hours; callers should crop or chunk first.
     *
     * <p>BlockEntities (chests, signs, etc.) and biomes are intentionally ignored — BuildProcess only knows how to
     * place vanilla block ids without state, so adding them here would silently lose data.
     */
    public static Schematic fromSpongeSchem(byte[] bytes, int maxCells) {
        CompoundTag root = readNbt(bytes);
        // v3 nests everything under "Schematic"; v2 is flat. Sniff which.
        CompoundTag s = root.contains("Schematic") ? root.getCompoundOrEmpty("Schematic") : root;
        int w = s.getShortOr("Width", (short) 0) & 0xFFFF;
        int h = s.getShortOr("Height", (short) 0) & 0xFFFF;
        int l = s.getShortOr("Length", (short) 0) & 0xFFFF;
        if (w <= 0 || h <= 0 || l <= 0) {
            throw new IllegalArgumentException("missing or zero Width/Height/Length");
        }
        if ((long) w * h * l > maxCells) {
            throw new IllegalArgumentException(
                    "schematic too large (" + (w * h * l) + " > " + maxCells + " blocks; crop first)");
        }
        // v3 path: blocks live under s.Blocks.{Palette,Data}
        CompoundTag blocksHolder = s.contains("Blocks") ? s.getCompoundOrEmpty("Blocks") : s;
        CompoundTag palette = blocksHolder.contains(PALETTE)
                ? blocksHolder.getCompoundOrEmpty(PALETTE)
                : (s.contains(PALETTE) ? s.getCompoundOrEmpty(PALETTE) : null);
        if (palette == null) {
            throw new IllegalArgumentException("Palette compound missing");
        }
        byte[] data = blocksHolder.contains("Data")
                ? blocksHolder.getByteArray("Data").orElse(new byte[0])
                : (s.contains("BlockData") ? s.getByteArray("BlockData").orElse(new byte[0]) : null);
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("BlockData missing");
        }
        List<Entry> entries = decodeBlocks(data, idByPaletteIndex(palette), w, h, l);
        entries.sort((a, b) -> Integer.compare(a.dy, b.dy));
        return new Schematic(w, h, l, entries);
    }

    /** The NBT compound of a {@code .schem} payload: GZIP'd first, raw if that fails. */
    private static CompoundTag readNbt(byte[] bytes) {
        try {
            return NbtIo.readCompressed(new java.io.ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
        } catch (Exception gzipFail) {
            try {
                return NbtIo.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes)));
            } catch (Exception rawFail) {
                IllegalArgumentException bad = new IllegalArgumentException(
                        "not a valid .schem NBT (tried gzip and raw): " + gzipFail.getMessage(), rawFail);
                bad.addSuppressed(gzipFail);
                throw bad;
            }
        }
    }

    /** The palette (block-state string to index) inverted to base block ids by index. */
    private static String[] idByPaletteIndex(CompoundTag palette) {
        int max = -1;
        for (String key : palette.keySet()) {
            max = Math.max(max, palette.getIntOr(key, 0));
        }
        if (max < 0) {
            throw new IllegalArgumentException("empty Palette");
        }
        String[] idByIdx = new String[max + 1];
        for (String key : palette.keySet()) {
            // Strip block-state suffix "[prop=val,...]" — BuildProcess only
            // places base blocks. Properties get dropped silently.
            int br = key.indexOf('[');
            String baseId = br >= 0 ? key.substring(0, br) : key;
            idByIdx[palette.getIntOr(key, 0)] = baseId;
        }
        return idByIdx;
    }

    /** Decodes varint-packed BlockData, X→Z→Y order, into entries; air cells are dropped. */
    private static List<Entry> decodeBlocks(byte[] data, String[] idByIdx, int w, int h, int l) {
        List<Entry> entries = new ArrayList<>();
        int i = 0;
        int idx = 0;
        while (i < data.length) {
            int value = 0;
            int shift = 0;
            while (true) {
                if (i >= data.length) {
                    throw new IllegalArgumentException("BlockData varint truncated at idx " + idx);
                }
                byte b = data[i++];
                value |= (b & 0x7F) << shift;
                if ((b & 0x80) == 0) {
                    break;
                }
                shift += 7;
                if (shift > 35) {
                    throw new IllegalArgumentException("varint too long");
                }
            }
            if (value < 0 || value >= idByIdx.length) {
                throw new IllegalArgumentException(
                        "palette idx " + value + " out of range [0," + (idByIdx.length - 1) + "]");
            }
            String id = idByIdx[value];
            if (id != null
                    && !"minecraft:air".equals(id)
                    && !"minecraft:cave_air".equals(id)
                    && !"minecraft:void_air".equals(id)) {
                int x = idx % w;
                int z = idx / w % l;
                int y = idx / (w * l);
                entries.add(new Entry(x, y, z, id));
            }
            idx++;
        }
        if (idx != w * h * l) {
            throw new IllegalArgumentException("BlockData count " + idx + " != W*H*L " + (w * h * l));
        }
        return entries;
    }
}
