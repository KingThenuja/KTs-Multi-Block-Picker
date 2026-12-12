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
        String[][] familyMappings = {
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
        for (String[] mappingRow : familyMappings) {
            for (int i = 1; i < mappingRow.length; i++) {
                FAMILIES.putIfAbsent(mappingRow[i], mappingRow[0]);
            }
        }
    }

    private static int tintFor(String id) {
        String blockPath = id.substring(id.indexOf(':') + 1);
        if (blockPath.equals("grass_block") || blockPath.equals("short_grass") || blockPath.equals("tall_grass")
                || blockPath.equals("fern") || blockPath.equals("large_fern")) {
            return 0x91BD59;
        }
        if (blockPath.equals("birch_leaves")) {
            return 0x80A755;
        }
        if (blockPath.equals("spruce_leaves")) {
            return 0x619961;
        }
        if (blockPath.equals("oak_leaves") || blockPath.equals("jungle_leaves") || blockPath.equals("acacia_leaves")
                || blockPath.equals("dark_oak_leaves") || blockPath.equals("mangrove_leaves") || blockPath.equals("vine")) {
            return 0x77AB2F;
        }
        return 0xFFFFFF;
    }

    private static NativeImage loadTexture(String id) {
        String namespace = id.substring(0, id.indexOf(':'));
        String blockPath = id.substring(id.indexOf(':') + 1);
        String baseName = blockPath.replaceAll("_(stairs|slab|wall|fence|fence_gate|button|pressure_plate)$", "");
        String[] candidatePaths = {
                blockPath, blockPath + "_top", blockPath + "_side", blockPath + "_front",
                baseName, baseName + "s", baseName + "_planks", baseName + "_block", baseName + "_top"
        };
        var resourceManager = Minecraft.getInstance().getResourceManager();
        for (String candidatePath : candidatePaths) {
            Identifier textureLocation = Identifier.fromNamespaceAndPath(namespace, "textures/block/" + candidatePath + ".png");
            var resource = resourceManager.getResource(textureLocation);
            if (resource.isPresent()) {
                try (InputStream inputStream = resource.get().open()) {
                    return NativeImage.read(inputStream);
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
            NativeImage texture = loadTexture(id);
            if (texture == null) {
                return null;
            }

            // first frame of animated strips
            int frameSize = Math.min(texture.getWidth(), texture.getHeight());
            int[] pixels = new int[frameSize * frameSize];
            for (int y = 0; y < frameSize; y++) {
                for (int x = 0; x < frameSize; x++) {
                    pixels[y * frameSize + x] = texture.getPixel(x, y); // ARGB
                }
            }
            texture.close();

            int tintRgb = tintFor(id);
            int tintRed = (tintRgb >> 16) & 0xFF;
            int tintGreen = (tintRgb >> 8) & 0xFF;
            int tintBlue = tintRgb & 0xFF;

            double[][] pixelLabs = new double[frameSize * frameSize][];
            double[] labSums = new double[3];
            double[] gridLightnessSums = new double[GRID * GRID];
            int[] gridPixelCounts = new int[GRID * GRID];
            // {count, L, a, b}
            Map<Integer, double[]> colorBuckets = new HashMap<>();
            long redSum = 0;
            long greenSum = 0;
            long blueSum = 0;
            int opaquePixelCount = 0;

            for (int y = 0; y < frameSize; y++) {
                for (int x = 0; x < frameSize; x++) {
                    int argb = pixels[y * frameSize + x];
                    if (((argb >>> 24) & 0xFF) < 16) {
                        continue;
                    }
                    int red = (argb >> 16) & 0xFF;
                    int green = (argb >> 8) & 0xFF;
                    int blue = argb & 0xFF;
                    red = red * tintRed / 255;
                    green = green * tintGreen / 255;
                    blue = blue * tintBlue / 255; // biome tint

                    double[] lab = ColorMath.srgbToLab(red, green, blue);
                    pixelLabs[y * frameSize + x] = lab;
                    labSums[0] += lab[0];
                    labSums[1] += lab[1];
                    labSums[2] += lab[2];
                    redSum += red;
                    greenSum += green;
                    blueSum += blue;
                    opaquePixelCount++;

                    int gridIndex = (y * GRID / frameSize) * GRID + (x * GRID / frameSize);
                    gridLightnessSums[gridIndex] += lab[0];
                    gridPixelCounts[gridIndex]++;

                    int bucketKey = ((red >> 4) << 8) | ((green >> 4) << 4) | (blue >> 4);
                    double[] bucket = colorBuckets.computeIfAbsent(bucketKey, ignored -> new double[4]);
                    bucket[0]++;
                    bucket[1] += lab[0];
                    bucket[2] += lab[1];
                    bucket[3] += lab[2];
                }
            }
            if (opaquePixelCount == 0) {
                return null;
            }

            double[] avgLab = {
                    labSums[0] / opaquePixelCount,
                    labSums[1] / opaquePixelCount,
                    labSums[2] / opaquePixelCount
            };

            double lightnessVariance = 0.0;
            double edgeDiffSum = 0.0;
            int edgeDiffCount = 0;
            int[] lightnessHistogram = new int[16];

            for (int y = 0; y < frameSize; y++) {
                for (int x = 0; x < frameSize; x++) {
                    double[] currentLab = pixelLabs[y * frameSize + x];
                    if (currentLab == null) {
                        continue;
                    }
                    double lightnessDelta = currentLab[0] - avgLab[0];
                    lightnessVariance += lightnessDelta * lightnessDelta;
                    lightnessHistogram[Math.min(15, (int) (currentLab[0] / 100.0 * 16))]++;

                    if (x + 1 < frameSize && pixelLabs[y * frameSize + x + 1] != null) {
                        edgeDiffSum += Math.abs(currentLab[0] - pixelLabs[y * frameSize + x + 1][0]);
                        edgeDiffCount++;
                    }
                    if (y + 1 < frameSize && pixelLabs[(y + 1) * frameSize + x] != null) {
                        edgeDiffSum += Math.abs(currentLab[0] - pixelLabs[(y + 1) * frameSize + x][0]);
                        edgeDiffCount++;
                    }
                }
            }

            double entropy = 0.0;
            for (int binCount : lightnessHistogram) {
                if (binCount == 0) {
                    continue;
                }
                double probability = (double) binCount / opaquePixelCount;
                entropy -= probability * Math.log(probability) / Math.log(2);
            }

            double[] grid = new double[GRID * GRID];
            for (int i = 0; i < grid.length; i++) {
                grid[i] = gridPixelCounts[i] == 0 ? avgLab[0] : gridLightnessSums[i] / gridPixelCounts[i];
            }

            List<double[]> sortedBuckets = new ArrayList<>(colorBuckets.values());
            sortedBuckets.sort((first, second) -> Double.compare(second[0], first[0]));
            int paletteCount = Math.min(3, sortedBuckets.size());
            double[][] palette = new double[paletteCount][4];
            double topBucketCoverage = 0.0;
            for (int i = 0; i < paletteCount; i++) {
                topBucketCoverage += sortedBuckets.get(i)[0];
            }
            for (int i = 0; i < paletteCount; i++) {
                double[] bucket = sortedBuckets.get(i);
                palette[i] = new double[]{
                        bucket[1] / bucket[0],
                        bucket[2] / bucket[0],
                        bucket[3] / bucket[0],
                        bucket[0] / topBucketCoverage
                };
            }

            boolean isFullCube;
            try {
                isFullCube = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (Throwable ignored) {
                isFullCube = true;
            }

            String blockPath = id.substring(id.indexOf(':') + 1);
            Set<String> tokens = new HashSet<>(Arrays.asList(blockPath.split("_")));
            String family = "misc";
            for (Map.Entry<String, String> familyEntry : FAMILIES.entrySet()) {
                if (blockPath.contains(familyEntry.getKey())) {
                    family = familyEntry.getValue();
                    break;
                }
            }

            int avgRgb = ((int) (redSum / opaquePixelCount) << 16)
                    | ((int) (greenSum / opaquePixelCount) << 8)
                    | (int) (blueSum / opaquePixelCount);

            double contrast = Math.sqrt(lightnessVariance / opaquePixelCount);
            double edge = edgeDiffCount == 0 ? 0.0 : edgeDiffSum / edgeDiffCount;

            return new BlockProfile(
                    block,
                    id,
                    avgLab,
                    ColorMath.labToLch(avgLab),
                    contrast,
                    edge,
                    entropy,
                    grid,
                    palette,
                    isFullCube,
                    tokens,
                    family,
                    avgRgb
            );
        } catch (Throwable ignored) {
            return null;
        }
    }
}
