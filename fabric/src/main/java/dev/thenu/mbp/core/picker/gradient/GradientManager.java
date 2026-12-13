package dev.thenu.mbp.core.picker.gradient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.thenu.mbp.core.math.BlockProfile;
import dev.thenu.mbp.core.math.ColorMath;
import dev.thenu.mbp.core.picker.HumanPicker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class GradientManager {
    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("KT's Multi Block Picker");
    private static final Path GRADIENTS_FILE = CONFIG_DIR.resolve("saved_gradients.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, List<String>> GRADIENTS = new LinkedHashMap<>();
    private static boolean isLoaded = false;

    private GradientManager() {}

    private static void ensureLoaded() {
        if (isLoaded) return;

        isLoaded = true;

        if (!Files.exists(GRADIENTS_FILE)) return;

        try (Reader r = Files.newBufferedReader(GRADIENTS_FILE)) {
            Map<String, List<String>> data = GSON.fromJson(r, new TypeToken<Map<String, List<String>>>() {}.getType());
            if (data != null) GRADIENTS.putAll(data);
        } catch (IOException | RuntimeException e) {
            System.err.println("[KtsMultiBlockPicker] Could not read gradients: " + e);
        }
    }

    private static void save() {
        try (Writer writer = Files.newBufferedWriter(GRADIENTS_FILE)) {
            GSON.toJson(GRADIENTS, writer);
        } catch (IOException e) {
            System.err.println("[KtsMultiBlockPicker] Could not save gradients: " + e);
        }
    }

    public static Map<String, List<String>> all() {
        ensureLoaded();
        return Collections.unmodifiableMap(GRADIENTS);
    }

    public static void put(String name, List<String> blockIds) {
        ensureLoaded();
        GRADIENTS.put(name, new ArrayList<>(blockIds));
        save();
    }

    public static boolean remove(String name) {
        ensureLoaded();
        boolean wasRemoved = GRADIENTS.remove(name) != null;
        if (wasRemoved) {
            save();
        }
        return wasRemoved;
    }

    public static List<String> fromHotbar(Inventory inventory) {
        List<String> blockIds = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof BlockItem blockItem) {
                String blockId = idOf(blockItem.getBlock());
                if (!blockIds.contains(blockId)) {
                    blockIds.add(blockId);
                }
            }
        }
        return blockIds;
    }

    public static int stepsApart(Block a, Block b) {
        ensureLoaded();
        String blockIdA = idOf(a);
        String blockIdB = idOf(b);
        int minSteps = -1;
        for (List<String> gradient : GRADIENTS.values()) {
            int indexA = gradient.indexOf(blockIdA);
            int indexB = gradient.indexOf(blockIdB);
            if (indexA >= 0 && indexB >= 0) {
                int distance = Math.abs(indexA - indexB);
                if (minSteps < 0 || distance < minSteps) {
                    minSteps = distance;
                }
            }
        }
        return minSteps;
    }

    public static List<String> autoFromInventory(Inventory inventory) {
        List<BlockProfile> profiles = new ArrayList<>();
        Set<Block> seenBlocks = new HashSet<>();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof BlockItem blockItem && seenBlocks.add(blockItem.getBlock())) {
                BlockProfile profile = HumanPicker.profile(blockItem.getBlock().defaultBlockState());
                if (profile != null && profile.fullCube()) {
                    profiles.add(profile);
                }
            }
        }
        List<String> orderedIds = new ArrayList<>();
        for (BlockProfile profile : order(profiles)) {
            orderedIds.add(profile.id());
        }
        return orderedIds;
    }

    public static List<BlockProfile> order(List<BlockProfile> input) {
        List<BlockProfile> orderedProfiles = new ArrayList<>(input);
        orderedProfiles.sort(Comparator.comparingDouble(profile -> profile.lab()[0]));
        int count = orderedProfiles.size();
        if (count < 3) {
            return orderedProfiles;
        }

        double bestCost = cost(orderedProfiles);
        boolean improved = true;
        int iteration = 0;
        while (improved && iteration++ < 100) {
            improved = false;

            for (int start = 0; start < count - 1; start++) {
                for (int end = start + 1; end < count; end++) {
                    List<BlockProfile> candidate = new ArrayList<>(orderedProfiles);
                    Collections.reverse(candidate.subList(start, end + 1));
                    double candidateCost = cost(candidate);
                    if (candidateCost < bestCost - 1e-9) {
                        orderedProfiles = candidate;
                        bestCost = candidateCost;
                        improved = true;
                    }
                }
            }
            for (int fromIndex = 0; fromIndex < count; fromIndex++) {
                for (int toIndex = 0; toIndex < count; toIndex++) {
                    if (fromIndex == toIndex) {
                        continue;
                    }
                    List<BlockProfile> candidate = new ArrayList<>(orderedProfiles);
                    candidate.add(toIndex, candidate.remove(fromIndex));
                    double candidateCost = cost(candidate);
                    if (candidateCost < bestCost - 1e-9) {
                        orderedProfiles = candidate;
                        bestCost = candidateCost;
                        improved = true;
                    }
                }
            }
        }
        return orderedProfiles;
    }

    private static double cost(List<BlockProfile> path) {
        double totalCost = 0.0;
        for (int i = 0; i + 1 < path.size(); i++) {
            BlockProfile current = path.get(i);
            BlockProfile next = path.get(i + 1);
            totalCost += ColorMath.deltaE2000(current.lab(), next.lab());
            totalCost += 2.0 * Math.max(0.0, current.lab()[0] - next.lab()[0]);
        }
        return totalCost;
    }

    public static String idOf(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }
}
