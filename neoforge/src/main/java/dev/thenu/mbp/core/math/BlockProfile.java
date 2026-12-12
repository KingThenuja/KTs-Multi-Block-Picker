package dev.thenu.mbp.core.math;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

public record BlockProfile(
        Block block,
        String id,
        // average color (Lab)
        double[] lab,
        // (L, Chroma, hue)
        double[] lch,
        // lightness
        double contrast,
        // mean neighboring-pixel lightness change
        double edge,
        // lightness histogram entropy
        double entropy,
        // 4x4 lightness layout
        double[] grid,
        // up to 3 dominant colors: {L, a, b, weight}
        double[][] palette,
        boolean fullCube,
        // name words like "mossy", "stone", "bricks"
        Set<String> tokens,
        // material family like "stone", "wood", "wool"
        String family,
        int avgRgb) {

    private static final int GRID = 4;

    private static final LinkedHashMap<String, String> FAMILIES = new LinkedHashMap<>();

    static {
        String[][] map = {
                {"stone", "cobblestone", "andesite", "diorite", "granite", "tuff", "deepslate", "basalt",
                        "blackstone", "calcite", "smooth_stone"},
                {"wood", "planks", "log", "stem", "hyphae", "wood", "bamboo", "mosaic"},
                {"wool", "wool", "carpet"},
                {"terracotta", "terracotta"},
                {"concrete", "concrete", "concrete_powder"},
                {"glass", "glass"},
                {"sand", "sand", "sandstone"},
                {"dirt", "dirt", "grass_block", "podzol", "mycelium", "mud", "coarse", "rooted"},
                {"metal", "iron", "gold", "copper", "netherite", "diamond", "emerald", "lapis", "redstone"},
                {"nether", "nether", "crimson", "warped", "soul", "magma", "glowstone"},
                {"end", "end_stone", "purpur", "chorus"},
                {"ice", "ice", "snow", "packed_ice"},
                {"brick", "brick", "bricks", "prismarine", "quartz"},
        };
        for (String[] row : map) {
            for (int i = 1; i < row.length; i++) FAMILIES.putIfAbsent(row[i], row[0]);
        }
    }

    private static int tintFor(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        if (path.equals("grass_block") || path.equals("short_grass") || path.equals("tall_grass")
                || path.equals("fern") || path.equals("large_fern")) return 0x91BD59;
        if (path.equals("birch_leaves")) return 0x80A755;
        if (path.equals("spruce_leaves")) return 0x619961;
        if (path.equals("oak_leaves") || path.equals("jungle_leaves") || path.equals("acacia_leaves")
                || path.equals("dark_oak_leaves") || path.equals("mangrove_leaves") || path.equals("vine"))
            return 0x77AB2F;
        return 0xFFFFFF;
    }

    private static NativeImage loadTexture(String id) {
        String ns = id.substring(0, id.indexOf(':'));
        String path = id.substring(id.indexOf(':') + 1);
        String base = path.replaceAll("_(stairs|slab|wall|fence|fence_gate|button|pressure_plate)$", "");
        String[] tries = {path, path + "_top", path + "_side", path + "_front",
                base, base + "s", base + "_planks", base + "_block", base + "_top"};
        var resources = Minecraft.getInstance().getResourceManager();
        for (String t : tries) {
            Identifier loc = Identifier.fromNamespaceAndPath(ns, "textures/block/" + t + ".png");
            var res = resources.getResource(loc);
            if (res.isPresent()) {
                try (InputStream in = res.get().open()) {
                    return NativeImage.read(in);
                } catch (IOException ignored) {
                    // try the next variant
                }
            }
        }
        return null;
    }

    public static BlockProfile analyze(BlockState state) {
        try {
            Block block = state.getBlock();
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();

            // Read the block's PNG straight from the resource manager (respects resource packs).
            NativeImage img = loadTexture(id);
            if (img == null) return null;
            // first frame of animated strips
            int size = Math.min(img.getWidth(), img.getHeight());
            int[] pixels = new int[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) pixels[y * size + x] = img.getPixel(x, y); // ARGB
            }
            img.close();
            int tint = tintFor(id);
            int tr = (tint >> 16) & 0xFF, tg = (tint >> 8) & 0xFF, tb = tint & 0xFF;

            double[][] labs = new double[size * size][];
            double[] sum = new double[3];
            double[] gridSum = new double[GRID * GRID];
            int[] gridN = new int[GRID * GRID];
            // {count, L, a, b, r, g, b}
            Map<Integer, double[]> buckets = new HashMap<>();
            long rSum = 0, gSum = 0, bSum = 0;
            int n = 0;

            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int argb = pixels[y * size + x];
                    if (((argb >>> 24) & 0xFF) < 16) continue;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    r = r * tr / 255; g = g * tg / 255; b = b * tb / 255; // biome tint
                    double[] lab = ColorMath.srgbToLab(r, g, b);
                    labs[y * size + x] = lab;
                    sum[0] += lab[0]; sum[1] += lab[1]; sum[2] += lab[2];
                    rSum += r; gSum += g; bSum += b;
                    n++;

                    int gi = (y * GRID / size) * GRID + (x * GRID / size);
                    gridSum[gi] += lab[0];
                    gridN[gi]++;

                    int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                    double[] bk = buckets.computeIfAbsent(key, k -> new double[4]);
                    bk[0]++; bk[1] += lab[0]; bk[2] += lab[1]; bk[3] += lab[2];
                }
            }
            if (n == 0) return null;

            double[] avg = {sum[0] / n, sum[1] / n, sum[2] / n};

            double var = 0, edgeSum = 0;
            int edgeN = 0;
            int[] hist = new int[16];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    double[] p = labs[y * size + x];
                    if (p == null) continue;
                    var += (p[0] - avg[0]) * (p[0] - avg[0]);
                    hist[Math.min(15, (int) (p[0] / 100.0 * 16))]++;
                    if (x + 1 < size && labs[y * size + x + 1] != null) {
                        edgeSum += Math.abs(p[0] - labs[y * size + x + 1][0]);
                        edgeN++;
                    }
                    if (y + 1 < size && labs[(y + 1) * size + x] != null) {
                        edgeSum += Math.abs(p[0] - labs[(y + 1) * size + x][0]);
                        edgeN++;
                    }
                }
            }
            double entropy = 0;
            for (int h : hist) {
                if (h == 0) continue;
                double pr = (double) h / n;
                entropy -= pr * Math.log(pr) / Math.log(2);
            }

            double[] grid = new double[GRID * GRID];
            for (int i = 0; i < grid.length; i++) grid[i] = gridN[i] == 0 ? avg[0] : gridSum[i] / gridN[i];

            List<double[]> top = new ArrayList<>(buckets.values());
            top.sort((p, q) -> Double.compare(q[0], p[0]));
            int pc = Math.min(3, top.size());
            double[][] palette = new double[pc][4];
            double covered = 0;
            for (int i = 0; i < pc; i++) covered += top.get(i)[0];
            for (int i = 0; i < pc; i++) {
                double[] bk = top.get(i);
                palette[i] = new double[]{bk[1] / bk[0], bk[2] / bk[0], bk[3] / bk[0], bk[0] / covered};
            }

            boolean full;
            try {
                full = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (Throwable t) {
                full = true;
            }

            String path = id.substring(id.indexOf(':') + 1);
            Set<String> tokens = new HashSet<>(Arrays.asList(path.split("_")));
            String family = "misc";
            for (Map.Entry<String, String> e : FAMILIES.entrySet()) {
                if (path.contains(e.getKey())) { family = e.getValue(); break; }
            }

            int avgRgb = (int) (rSum / n) << 16 | (int) (gSum / n) << 8 | (int) (bSum / n);
            return new BlockProfile(block, id, avg, ColorMath.labToLch(avg), Math.sqrt(var / n),
                    edgeN == 0 ? 0 : edgeSum / edgeN, entropy, grid, palette, full, tokens, family, avgRgb);
        } catch (Throwable t) {
            return null;
        }
    }
}