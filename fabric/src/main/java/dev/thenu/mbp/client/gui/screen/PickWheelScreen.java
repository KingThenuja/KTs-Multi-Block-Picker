package dev.thenu.mbp.client.gui.screen;

import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.config.ModConfigManager;
import dev.thenu.mbp.core.picker.HumanPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class PickWheelScreen extends Screen {
    private static final int MAX_SLOT_RADIUS = 20;
    private static final int MIN_SLOT_RADIUS = 7;
    private static final int SLOT_GAP = 3;
    private static final int MAX_DEADZONE = 22;
    private static final int LABEL_SPACE = 28;

    private static final Logger LOGGER = LoggerFactory.getLogger("blockwheel");

    private record PlacedSlot(HumanPicker.Candidate candidate, int offsetX, int offsetY) {}

    private record WheelLayout(
            int slotRadius,
            int[] ringRadii,
            int[] ringCounts,
            double[] ringAngleOffsets,
            int[] ringStartIndices,
            List<PlacedSlot> placedSlots) {}

    private final ModConfig config;
    private final List<HumanPicker.Candidate> candidates;
    private WheelLayout layout;
    private int hoveredIndex = -1;
    private boolean isFinished = false;

    private PickWheelScreen(ModConfig config, List<HumanPicker.Candidate> candidates) {
        super(Component.literal("Block Wheel"));
        this.config = config;
        this.candidates = candidates;
    }

    public static boolean tryOpen(ModConfig config) {
        if (!config.enableMod) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.gui.screen() != null) {
            return false;
        }
        if (!config.isModifierPressed()) {
            return false;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult blockHit) || blockHit.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        BlockState targetState = minecraft.level.getBlockState(blockHit.getBlockPos());
        List<HumanPicker.Candidate> foundCandidates = HumanPicker.pick(targetState, minecraft.player.getInventory(), config);
        if (foundCandidates.isEmpty()) {
            return false;
        }

        minecraft.setScreenAndShow(new PickWheelScreen(config, foundCandidates));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (!config.isModifierPressed()) {
            finish();
        }
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (hoveredIndex >= 0) {
            finish();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void finish() {
        if (isFinished) {
            return;
        }
        isFinished = true;
        if (hoveredIndex >= 0 && layout != null) {
            select(layout.placedSlots().get(hoveredIndex).candidate());
        }
        onClose();
    }

    private WheelLayout computeLayout() {
        int candidateCount = candidates.size();
        int ringCount = Math.clamp(config.numberOfRings, 1, 5);
        ringCount = Math.clamp(candidateCount / 2, 1, ringCount);
        int halfScreenSize = Math.min(width, height) / 2;

        for (int slotRadius = MAX_SLOT_RADIUS; slotRadius >= MIN_SLOT_RADIUS; slotRadius--) {
            int ringSpacing = 2 * slotRadius + SLOT_GAP;
            int baseInnerRadius = slotRadius * 3 + 4;
            int maxOuterRadius = halfScreenSize - slotRadius - LABEL_SPACE;
            for (int radiusGrowth = 0; ; radiusGrowth += 4) {
                int innerRadius = baseInnerRadius + radiusGrowth;
                if (innerRadius + (ringCount - 1) * ringSpacing > maxOuterRadius) {
                    break;
                }
                int[] ringCapacities = capacities(innerRadius, ringSpacing, ringCount, slotRadius);
                if (sum(ringCapacities) >= candidateCount) {
                    return buildLayout(slotRadius, innerRadius, ringSpacing, ringCount, ringCapacities);
                }
            }
        }

        int slotRadius = MIN_SLOT_RADIUS;
        int innerRadius = slotRadius * 2 + 8;
        int maxOuterRadius = halfScreenSize - slotRadius - LABEL_SPACE;
        int ringSpacing = 2 * slotRadius + SLOT_GAP;
        if (ringCount > 1 && innerRadius + (ringCount - 1) * ringSpacing > maxOuterRadius) {
            ringSpacing = Math.max(slotRadius + SLOT_GAP, (maxOuterRadius - innerRadius) / (ringCount - 1));
        }
        return buildLayout(
                slotRadius,
                innerRadius,
                ringSpacing,
                ringCount,
                capacities(innerRadius, ringSpacing, ringCount, slotRadius)
        );
    }

    private static int[] capacities(int innerRadius, int ringSpacing, int ringCount, int slotRadius) {
        int[] ringCapacities = new int[ringCount];
        for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
            double halfAngleSin = (slotRadius + SLOT_GAP / 2.0) / (innerRadius + ringIndex * ringSpacing);
            ringCapacities[ringIndex] = halfAngleSin >= 1.0
                    ? 1
                    : Math.max(1, (int) Math.floor(Math.PI / Math.asin(halfAngleSin)));
        }
        return ringCapacities;
    }

    private WheelLayout buildLayout(
            int slotRadius,
            int innerRadius,
            int ringSpacing,
            int ringCount,
            int[] ringCapacities) {
        int candidateCount = candidates.size();
        int[] ringRadii = new int[ringCount];
        for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
            ringRadii[ringIndex] = innerRadius + ringIndex * ringSpacing;
        }
        int[] ringCounts = distribute(candidateCount, ringRadii, ringCapacities);

        List<HumanPicker.Candidate> byRelevance = new ArrayList<>(candidates);
        byRelevance.sort(Comparator.comparingDouble(HumanPicker.Candidate::distance));

        double[] ringAngleOffsets = new double[ringCount];
        int[] ringStartIndices = new int[ringCount];
        List<PlacedSlot> placedSlots = new ArrayList<>();
        int assignedCount = 0;

        for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
            ringStartIndices[ringIndex] = placedSlots.size();
            List<HumanPicker.Candidate> ringGroup = new ArrayList<>(
                    byRelevance.subList(assignedCount, assignedCount + ringCounts[ringIndex])
            );
            assignedCount += ringCounts[ringIndex];
            ringGroup.sort(Comparator.comparingDouble(candidate -> luminance(candidate.avgRgb())));
            ringAngleOffsets[ringIndex] = (ringIndex % 2 == 1 && ringCounts[ringIndex] > 1)
                    ? Math.PI / ringCounts[ringIndex]
                    : 0.0;

            for (int slotInRing = 0; slotInRing < ringGroup.size(); slotInRing++) {
                double angleRad = -Math.PI / 2.0
                        + ringAngleOffsets[ringIndex]
                        + slotInRing * 2.0 * Math.PI / ringCounts[ringIndex];
                placedSlots.add(new PlacedSlot(
                        ringGroup.get(slotInRing),
                        (int) Math.round(Math.cos(angleRad) * ringRadii[ringIndex]),
                        (int) Math.round(Math.sin(angleRad) * ringRadii[ringIndex])
                ));
            }
        }
        return new WheelLayout(slotRadius, ringRadii, ringCounts, ringAngleOffsets, ringStartIndices, placedSlots);
    }

    private static int[] distribute(int candidateCount, int[] ringRadii, int[] ringCapacities) {
        int ringCount = ringRadii.length;
        int[] effectiveCapacities = ringCapacities.clone();
        if (sum(effectiveCapacities) < candidateCount) {
            Arrays.fill(effectiveCapacities, Integer.MAX_VALUE);
        }

        double totalRadius = 0.0;
        for (int radius : ringRadii) {
            totalRadius += radius;
        }

        int[] ringCounts = new int[ringCount];
        int assignedTotal = 0;
        for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
            ringCounts[ringIndex] = Math.max(
                    1,
                    Math.min(effectiveCapacities[ringIndex], (int) Math.round(candidateCount * ringRadii[ringIndex] / totalRadius))
            );
            assignedTotal += ringCounts[ringIndex];
        }

        while (assignedTotal > candidateCount) {
            int densestRing = -1;
            for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
                if (ringCounts[ringIndex] > 1 && (densestRing < 0
                        || (double) ringCounts[ringIndex] / ringRadii[ringIndex]
                        > (double) ringCounts[densestRing] / ringRadii[densestRing])) {
                    densestRing = ringIndex;
                }
            }
            if (densestRing < 0) {
                break;
            }
            ringCounts[densestRing]--;
            assignedTotal--;
        }

        while (assignedTotal < candidateCount) {
            int sparsestRing = -1;
            for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
                if (ringCounts[ringIndex] < effectiveCapacities[ringIndex] && (sparsestRing < 0
                        || (double) ringCounts[ringIndex] / ringRadii[ringIndex]
                        < (double) ringCounts[sparsestRing] / ringRadii[sparsestRing])) {
                    sparsestRing = ringIndex;
                }
            }
            if (sparsestRing < 0) {
                break;
            }
            ringCounts[sparsestRing]++;
            assignedTotal++;
        }
        return ringCounts;
    }

    private static int sum(int[] values) {
        int total = 0;
        for (int value : values) {
            total += value;
        }
        return total;
    }

    private static double luminance(int rgb) {
        return 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int centerX = width / 2;
        int centerY = height / 2;

        layout = computeLayout();
        WheelLayout currentLayout = layout;
        int ringCount = currentLayout.ringRadii().length;
        int slotRadius = currentLayout.slotRadius();
        int deadzoneRadius = Math.min(MAX_DEADZONE, currentLayout.ringRadii()[0] / 3);
        float iconScale = Math.min(1f, (slotRadius * 2 - 8) / 16f);

        double deltaX = mouseX - centerX;
        double deltaY = mouseY - centerY;
        double cursorDistance = Math.sqrt(deltaX * deltaX + deltaY * deltaY);
        hoveredIndex = -1;

        if (cursorDistance > deadzoneRadius) {
            int nearestRing = 0;
            for (int ringIndex = 1; ringIndex < ringCount; ringIndex++) {
                if (Math.abs(cursorDistance - currentLayout.ringRadii()[ringIndex])
                        < Math.abs(cursorDistance - currentLayout.ringRadii()[nearestRing])) {
                    nearestRing = ringIndex;
                }
            }
            int slotsInRing = currentLayout.ringCounts()[nearestRing];
            double sliceAngle = 2.0 * Math.PI / slotsInRing;
            double relativeAngle = Math.atan2(deltaY, deltaX) + Math.PI / 2.0 - currentLayout.ringAngleOffsets()[nearestRing];
            relativeAngle = (relativeAngle % (2.0 * Math.PI) + 2.0 * Math.PI) % (2.0 * Math.PI);
            hoveredIndex = currentLayout.ringStartIndices()[nearestRing]
                    + (int) Math.round(relativeAngle / sliceAngle) % slotsInRing;
        }

        fillCircle(graphics, centerX, centerY, deadzoneRadius, 0x90000000);

        for (int index = 0; index < currentLayout.placedSlots().size(); index++) {
            PlacedSlot placedSlot = currentLayout.placedSlots().get(index);
            int slotCenterX = centerX + placedSlot.offsetX();
            int slotCenterY = centerY + placedSlot.offsetY();
            boolean isHovered = index == hoveredIndex;
            int drawRadius = isHovered ? slotRadius + 3 : slotRadius;

            fillCircle(graphics, slotCenterX, slotCenterY, drawRadius, 0xFF000000 | placedSlot.candidate().avgRgb());
            fillCircle(graphics, slotCenterX, slotCenterY, Math.max(1, drawRadius - 3), isHovered ? 0xF0303030 : 0xE0181818);

            graphics.pose().pushMatrix();
            graphics.pose().translate(slotCenterX, slotCenterY);
            graphics.pose().scale(iconScale, iconScale);
            graphics.item(placedSlot.candidate().stack(), -8, -8);
            graphics.pose().popMatrix();
        }

        if (hoveredIndex >= 0) {
            HumanPicker.Candidate hoveredCandidate = currentLayout.placedSlots().get(hoveredIndex).candidate();
            int outerRadius = currentLayout.ringRadii()[ringCount - 1];
            int labelY = Math.min(centerY + outerRadius + slotRadius + 10, height - 26);
            graphics.centeredText(font, hoveredCandidate.stack().getHoverName(), centerX, labelY, 0xFFFFFFFF);
            graphics.centeredText(font, Component.literal(hoveredCandidate.role()), centerX, labelY + 11, 0xFFAAAAAA);
        }
    }

    private static void fillCircle(GuiGraphicsExtractor graphics, int centerX, int centerY, int radius, int color) {
        for (int offsetY = -radius; offsetY <= radius; offsetY++) {
            int halfChord = (int) Math.sqrt((double) radius * radius - (double) offsetY * offsetY);
            graphics.fill(centerX - halfChord, centerY + offsetY, centerX + halfChord + 1, centerY + offsetY + 1, color);
        }
    }

    private void select(HumanPicker.Candidate candidate) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        Inventory inventory = minecraft.player.getInventory();
        int slot = candidate.slot();

        if (slot < 0) {
            var item = candidate.stack().getItem();
            for (int hotbarSlot = 0; hotbarSlot < 9; hotbarSlot++) {
                if (inventory.getItem(hotbarSlot).is(item)) {
                    inventory.setSelectedSlot(hotbarSlot);
                    return;
                }
            }
            int targetHotbarSlot = inventory.getSelectedSlot();
            for (int hotbarSlot = 0; hotbarSlot < 9; hotbarSlot++) {
                if (inventory.getItem(hotbarSlot).isEmpty()) {
                    targetHotbarSlot = hotbarSlot;
                    break;
                }
            }
            inventory.setSelectedSlot(targetHotbarSlot);
            ItemStack stackToGive = candidate.stack().copy();
            inventory.setItem(targetHotbarSlot, stackToGive);
            minecraft.gameMode.handleCreativeModeItemAdd(stackToGive, 36 + targetHotbarSlot);
            if (ModConfigManager.CONFIG.showLogs) {
                LOGGER.info("Gave {} in hotbar slot {}", stackToGive.getHoverName().getString(), targetHotbarSlot);
            }
            return;
        }

        if (slot < 9) {
            inventory.setSelectedSlot(slot);
        } else {
            minecraft.gameMode.handleContainerInput(
                    minecraft.player.inventoryMenu.containerId,
                    slot,
                    inventory.getSelectedSlot(),
                    ContainerInput.SWAP,
                    minecraft.player
            );
        }
    }
}
