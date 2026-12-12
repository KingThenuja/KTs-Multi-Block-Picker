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
import java.util.concurrent.ConcurrentHashMap;

public final class HumanPicker {

    public record Candidate(ItemStack stack, int slot, double distance, String role, int avgRgb) {}

    private record ScoredCandidate(
            BlockProfile profile,
            ItemStack stack,
            int slot,
            double dissimilarity,
            int gradientStep) {}

    private static final Map<Block, BlockProfile> PROFILE_CACHE = new ConcurrentHashMap<>();
    private static final Set<Block> FAILED_BLOCKS = ConcurrentHashMap.newKeySet();

    private HumanPicker() {}

    public static void clearCache() {
        PROFILE_CACHE.clear();
        FAILED_BLOCKS.clear();
    }

    public static void warmUp() {
        Thread warmUpThread = new Thread(() -> {
            for (var item : BuiltInRegistries.ITEM) {
                if (item instanceof BlockItem blockItem) {
                    profile(blockItem.getBlock().defaultBlockState());
                }
            }
        }, "mbp-warmup");
        warmUpThread.setDaemon(true);
        warmUpThread.start();
    }

    public static BlockProfile profile(BlockState state) {
        Block block = state.getBlock();
        BlockProfile cachedProfile = PROFILE_CACHE.get(block);
        if (cachedProfile == null && !FAILED_BLOCKS.contains(block)) {
            cachedProfile = BlockProfile.analyze(state);
            if (cachedProfile != null) {
                PROFILE_CACHE.put(block, cachedProfile);
            } else {
                FAILED_BLOCKS.add(block);
            }
        }
        return cachedProfile;
    }

    public static List<Candidate> pick(BlockState targetState, Inventory inventory, ModConfig config) {
        BlockProfile targetProfile = profile(targetState);
        if (targetProfile == null) {
            return List.of();
        }

        Set<Block> seenBlocks = new HashSet<>();
        seenBlocks.add(targetProfile.block());
        List<ScoredCandidate> pool = new ArrayList<>();
        var player = Minecraft.getInstance().player;
        boolean useAllCreativeBlocks = config.creativeUsesAllBlocks && player != null && player.isCreative();

        if (useAllCreativeBlocks) {
            for (var item : BuiltInRegistries.ITEM) {
                if (!(item instanceof BlockItem blockItem)) {
                    continue;
                }
                Block block = blockItem.getBlock();
                if (block == Blocks.AIR || !seenBlocks.add(block)) {
                    continue;
                }
                BlockProfile candidateProfile = profile(block.defaultBlockState());
                if (candidateProfile == null) {
                    continue;
                }
                if (config.preferFullCubes && targetProfile.fullCube() && !candidateProfile.fullCube()) {
                    continue;
                }
                int gradientStep = config.useGradients
                        ? GradientManager.stepsApart(targetProfile.block(), block)
                        : -1;
                double score = dissimilarity(targetProfile, candidateProfile, gradientStep, config);
                pool.add(new ScoredCandidate(candidateProfile, new ItemStack(blockItem), -1, score, gradientStep));
            }
        } else {
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
                    continue;
                }
                Block block = blockItem.getBlock();
                if (!seenBlocks.add(block)) {
                    continue;
                }
                BlockProfile candidateProfile = profile(block.defaultBlockState());
                if (candidateProfile == null) {
                    continue;
                }

                int gradientStep = config.useGradients
                        ? GradientManager.stepsApart(targetProfile.block(), block)
                        : -1;
                double score = dissimilarity(targetProfile, candidateProfile, gradientStep, config);
                pool.add(new ScoredCandidate(candidateProfile, stack.copyWithCount(1), slot, score, gradientStep));
            }
        }

        if (pool.isEmpty()) {
            return List.of();
        }
        pool.sort(Comparator.comparingDouble(ScoredCandidate::dissimilarity));

        pool.removeIf(candidate -> candidate.dissimilarity > config.maxDissimilarity);
        if (pool.isEmpty()) {
            return List.of();
        }

        int targetCount = Math.min(config.numberOfSuggestions, pool.size());
        double relevanceWeight = 1.0 - clamp(config.diversity, 0.0, 1.0);
        List<ScoredCandidate> selected = new ArrayList<>();
        selected.add(pool.remove(0));

        while (selected.size() < targetCount && !pool.isEmpty()) {
            ScoredCandidate bestCandidate = null;
            double bestMmrScore = -1e9;
            for (ScoredCandidate candidate : pool) {
                double relevance = Math.exp(-candidate.dissimilarity * 2.2);
                double maxSimilarity = 0.0;
                for (ScoredCandidate chosen : selected) {
                    maxSimilarity = Math.max(
                            maxSimilarity,
                            Math.exp(-ColorMath.deltaE2000(candidate.profile.lab(), chosen.profile.lab()) / 12.0)
                    );
                }
                double mmrScore = relevanceWeight * relevance - (1.0 - relevanceWeight) * maxSimilarity;
                if (mmrScore > bestMmrScore) {
                    bestMmrScore = mmrScore;
                    bestCandidate = candidate;
                }
            }
            selected.add(bestCandidate);
            pool.remove(bestCandidate);
        }

        List<Candidate> suggestions = new ArrayList<>();
        for (ScoredCandidate candidate : selected) {
            String role = role(targetProfile, candidate.profile, candidate.dissimilarity);
            if (candidate.gradientStep >= 0) {
                role += " (gradient)";
            }
            suggestions.add(new Candidate(
                    candidate.stack,
                    candidate.slot,
                    candidate.dissimilarity,
                    role,
                    candidate.profile.avgRgb()
            ));
        }

        Map<ItemStack, Double> lightnessByStack = new IdentityHashMap<>();
        for (ScoredCandidate candidate : selected) {
            lightnessByStack.put(candidate.stack, candidate.profile.lab()[0]);
        }
        suggestions.sort(Comparator.comparingDouble(candidate -> lightnessByStack.get(candidate.stack())));
        return suggestions;
    }

    private static double dissimilarity(
            BlockProfile targetProfile,
            BlockProfile candidateProfile,
            int gradientStep,
            ModConfig config) {
        double normalizedSaturation = clamp(targetProfile.lch()[1] / 40.0, 0.0, 1.0);
        double textureBoost = 1.0 + (1.0 - normalizedSaturation) * 0.6;

        double colorDistance = ColorMath.deltaE2000(targetProfile.lab(), candidateProfile.lab()) / 40.0;
        double paletteDistance = paletteDistance(targetProfile.palette(), candidateProfile.palette()) / 40.0;

        double layoutDiff = 0.0;
        for (int i = 0; i < targetProfile.grid().length; i++) {
            layoutDiff += Math.abs(targetProfile.grid()[i] - candidateProfile.grid()[i]);
        }
        layoutDiff /= targetProfile.grid().length;

        double textureDistance = 0.35 * Math.abs(targetProfile.contrast() - candidateProfile.contrast()) / 15.0
                + 0.25 * Math.abs(targetProfile.edge() - candidateProfile.edge()) / 8.0
                + 0.15 * Math.abs(targetProfile.entropy() - candidateProfile.entropy()) / 1.5
                + 0.25 * layoutDiff / 25.0;

        double dissimilarityScore = 0.40 * colorDistance
                + 0.20 * paletteDistance
                + 0.22 * textureBoost * textureDistance;

        if (targetProfile.family().equals(candidateProfile.family()) && !targetProfile.family().equals("misc")) {
            dissimilarityScore *= 0.80;
        }
        dissimilarityScore *= 1.0 - 0.15 * jaccard(targetProfile.tokens(), candidateProfile.tokens());

        if (config.preferFullCubes && targetProfile.fullCube() && !candidateProfile.fullCube()) {
            dissimilarityScore += 0.35;
        }

        if (gradientStep >= 0) {
            dissimilarityScore *= 0.55 + 0.05 * Math.min(gradientStep, 6);
        }

        return dissimilarityScore;
    }

    private static double paletteDistance(double[][] paletteA, double[][] paletteB) {
        return 0.5 * (directedDistance(paletteA, paletteB) + directedDistance(paletteB, paletteA));
    }

    private static double directedDistance(double[][] sourcePalette, double[][] targetPalette) {
        double totalDistance = 0.0;
        for (double[] sourceColor : sourcePalette) {
            double closestMatch = Double.MAX_VALUE;
            for (double[] targetColor : targetPalette) {
                closestMatch = Math.min(closestMatch, ColorMath.deltaE2000(sourceColor, targetColor)); // uses first 3 entries (L,a,b)
            }
            totalDistance += sourceColor[3] * closestMatch;
        }
        return totalDistance;
    }

    private static String role(BlockProfile targetProfile, BlockProfile candidateProfile, double dissimilarityScore) {
        if (dissimilarityScore < 0.12) {
            return "Match";
        }
        double lightnessDiff = candidateProfile.lab()[0] - targetProfile.lab()[0];
        double warmthDiff = (candidateProfile.lab()[2] + 0.5 * candidateProfile.lab()[1])
                - (targetProfile.lab()[2] + 0.5 * targetProfile.lab()[1]);
        if (Math.abs(lightnessDiff) >= 4.0 && Math.abs(lightnessDiff) >= Math.abs(warmthDiff)) {
            return lightnessDiff < 0.0 ? "Darker" : "Lighter";
        }
        if (Math.abs(warmthDiff) >= 4.0) {
            return warmthDiff > 0.0 ? "Warmer" : "Cooler";
        }
        return "Accent";
    }

    private static double jaccard(Set<String> setA, Set<String> setB) {
        int intersectionCount = 0;
        for (String token : setA) {
            if (setB.contains(token)) {
                intersectionCount++;
            }
        }
        int unionCount = setA.size() + setB.size() - intersectionCount;
        return unionCount == 0 ? 0.0 : (double) intersectionCount / unionCount;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
