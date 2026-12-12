package dev.thenu.mbp.core.picker;

import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.core.math.BlockProfile;
import dev.thenu.mbp.core.math.ColorMath;
import dev.thenu.mbp.core.picker.gradient.GradientManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Picks blocks the way a builder would, in four stages:
 *  1. Dissimilarity: CIEDE2000 colour + dominant palette + texture (contrast, busyness,
 *     noise, layout), with weights that adapt to the target (grey blocks lean on texture,
 *     saturated blocks lean on hue).
 *  2. Context: material family, shared name words, full-cube preference, saved gradients.
 *  3. Diversity: maximal-marginal-relevance so you don't get six near-duplicates.
 *  4. Roles + ordering: each pick is labelled (Match / Darker / Lighter / Warmer / Cooler /
 *     Accent) and the wheel is ordered dark -> light so it reads as a gradient.
 */
public final class HumanPicker {

    public record Candidate(ItemStack stack, int slot, double distance, String role, int avgRgb) {}

    private record Scored(BlockProfile profile, ItemStack stack, int slot, double d, int gradientStep) {}

    private static final Map<Block, BlockProfile> CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<Block> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private HumanPicker() {}

    public static void clearCache() {
        CACHE.clear();
        FAILED.clear();
    }

    /** Pre-computes every block's profile on a background thread so creative mode opens instantly. */
    public static void warmUp() {
        Thread t = new Thread(() -> {
            for (var item : BuiltInRegistries.ITEM) {
                if (item instanceof BlockItem bi) profile(bi.getBlock().defaultBlockState());
            }
        }, "mbp-warmup");
        t.setDaemon(true);
        t.start();
    }

    public static BlockProfile profile(BlockState state) {
        Block b = state.getBlock();
        BlockProfile p = CACHE.get(b);
        if (p == null && !FAILED.contains(b)) {
            p = BlockProfile.analyze(state);
            if (p != null) CACHE.put(b, p);
            else FAILED.add(b);
        }
        return p;
    }

    public static List<Candidate> pick(BlockState targetState, Inventory inv, ModConfig cfg) {
        BlockProfile t = profile(targetState);
        if (t == null) return List.of();

        // Stage 1 + 2: score every distinct block in the main inventory
        Set<Block> seen = new HashSet<>();
        seen.add(t.block());
        List<Scored> pool = new ArrayList<>();
        var player = Minecraft.getInstance().player;
        boolean creative = cfg.creativeUsesAllBlocks && player != null && player.isCreative();
        if (creative) {
            // Creative: every block in the game is a candidate (slot -1 = not in the inventory).
            for (var item : BuiltInRegistries.ITEM) {
                if (!(item instanceof BlockItem bi)) continue;
                Block block = bi.getBlock();
                if (block == Blocks.AIR || !seen.add(block)) continue;
                BlockProfile c = profile(block.defaultBlockState());
                if (c == null) continue;
                if (cfg.preferFullCubes && t.fullCube() && !c.fullCube()) continue;
                int step = cfg.useGradients ? GradientManager.stepsApart(t.block(), block) : -1;
                pool.add(new Scored(c, new ItemStack(bi), -1, dissimilarity(t, c, step, cfg), step));
            }
        }
        for (int i = 0; !creative && i < 36; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem bi)) continue;
            Block block = bi.getBlock();
            if (!seen.add(block)) continue;
            BlockProfile c = profile(block.defaultBlockState());
            if (c == null) continue;

            int step = cfg.useGradients ? GradientManager.stepsApart(t.block(), block) : -1;
            pool.add(new Scored(c, stack.copyWithCount(1), i, dissimilarity(t, c, step, cfg), step));
        }
        if (pool.isEmpty()) return List.of();
        pool.sort(Comparator.comparingDouble(Scored::d));

        // Don't pad the wheel with unrelated blocks: drop anything past the cutoff.
        pool.removeIf(s -> s.d > cfg.maxDissimilarity);
        if (pool.isEmpty()) return List.of();

        // Stage 3: diversity-aware selection (MMR)
        int n = Math.min(cfg.numberOfSuggestions, pool.size());
        double lambda = 1.0 - Math.max(0, Math.min(1, cfg.diversity));
        List<Scored> chosen = new ArrayList<>();
        chosen.add(pool.remove(0)); // the single closest block is always in
        while (chosen.size() < n && !pool.isEmpty()) {
            Scored best = null;
            double bestScore = -1e9;
            for (Scored s : pool) {
                double relevance = Math.exp(-s.d * 2.2);
                double maxSim = 0;
                for (Scored c : chosen) {
                    maxSim = Math.max(maxSim,
                            Math.exp(-ColorMath.deltaE2000(s.profile.lab(), c.profile.lab()) / 12.0));
                }
                double mmr = lambda * relevance - (1 - lambda) * maxSim;
                if (mmr > bestScore) { bestScore = mmr; best = s; }
            }
            chosen.add(best);
            pool.remove(best);
        }

        // Stage 4: roles + dark->light ordering
        List<Candidate> out = new ArrayList<>();
        for (Scored s : chosen) {
            String role = role(t, s.profile, s.d);
            if (s.gradientStep >= 0) role += " (gradient)";
            out.add(new Candidate(s.stack, s.slot, s.d, role, s.profile.avgRgb()));
        }
        Map<ItemStack, Double> lightness = new IdentityHashMap<>();
        for (Scored s : chosen) lightness.put(s.stack, s.profile.lab()[0]);
        out.sort(Comparator.comparingDouble(c -> lightness.get(c.stack())));
        return out;
    }

    private static double dissimilarity(BlockProfile t, BlockProfile c, int gradientStep, ModConfig cfg) {
        // Gray targets: hue means little, texture means a lot. Saturated targets: the opposite.
        double sat = clamp(t.lch()[1] / 40.0, 0, 1);
        double textureBoost = 1 + (1 - sat) * 0.6;

        double color = ColorMath.deltaE2000(t.lab(), c.lab()) / 40.0;
        double palette = paletteDistance(t.palette(), c.palette()) / 40.0;

        double layout = 0;
        for (int i = 0; i < t.grid().length; i++) layout += Math.abs(t.grid()[i] - c.grid()[i]);
        layout /= t.grid().length;

        double texture = 0.35 * Math.abs(t.contrast() - c.contrast()) / 15.0
                + 0.25 * Math.abs(t.edge() - c.edge()) / 8.0
                + 0.15 * Math.abs(t.entropy() - c.entropy()) / 1.5
                + 0.25 * layout / 25.0;

        double d = 0.40 * color + 0.20 * palette + 0.22 * textureBoost * texture;

        // material awareness: same family reads as "same stuff", shared words like "stone"/"bricks"
        if (t.family().equals(c.family()) && !t.family().equals("misc")) d *= 0.80;
        d *= 1.0 - 0.15 * jaccard(t.tokens(), c.tokens());

        // a stair or slab rarely substitutes for a full block
        if (cfg.preferFullCubes && t.fullCube() && !c.fullCube()) d += 0.35;

        // saved gradient: neighbours along the ramp are strongly preferred
        if (gradientStep >= 0) d *= 0.55 + 0.05 * Math.min(gradientStep, 6);

        return d;
    }

    /** Symmetric palette distance: every dominant colour should have a near counterpart. */
    private static double paletteDistance(double[][] a, double[][] b) {
        return 0.5 * (directed(a, b) + directed(b, a));
    }

    private static double directed(double[][] a, double[][] b) {
        double total = 0;
        for (double[] ca : a) {
            double best = Double.MAX_VALUE;
            for (double[] cb : b) {
                best = Math.min(best, ColorMath.deltaE2000(ca, cb)); // uses first 3 entries (L,a,b)
            }
            total += ca[3] * best;
        }
        return total;
    }

    private static String role(BlockProfile t, BlockProfile c, double d) {
        if (d < 0.12) return "Match";
        double dL = c.lab()[0] - t.lab()[0];
        double warmth = (c.lab()[2] + 0.5 * c.lab()[1]) - (t.lab()[2] + 0.5 * t.lab()[1]);
        if (Math.abs(dL) >= 4 && Math.abs(dL) >= Math.abs(warmth)) return dL < 0 ? "Darker" : "Lighter";
        if (Math.abs(warmth) >= 4) return warmth > 0 ? "Warmer" : "Cooler";
        return "Accent";
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        int inter = 0;
        for (String s : a) if (b.contains(s)) inter++;
        int union = a.size() + b.size() - inter;
        return union == 0 ? 0 : (double) inter / union;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}