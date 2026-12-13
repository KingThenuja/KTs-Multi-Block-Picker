package dev.thenu.compat.clothconfig;

import com.mojang.blaze3d.platform.InputConstants;
import dev.thenu.mbp.MultiBlockPickerClient;
import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.config.ModConfigManager;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ClothConfigScreen {
    public static Screen create(Screen parent){
        ConfigBuilder builder = ConfigBuilder.create().setParentScreen(parent).setTitle(Component.
                translatable("text.mbp.config.title")).setSavingRunnable(ModConfigManager::saveConfig);

        ConfigCategory general = builder.getOrCreateCategory(Component.
                translatable("text.mbp.config.category.general"));

        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        ModConfig config = ModConfigManager.CONFIG;

        general.addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.mbp.config.option.enable_mod"), config.enableMod)
                .setDefaultValue(true)
                .setSaveConsumer(v -> config.enableMod = v)
                .build());

        KeyMapping km = MultiBlockPickerClient.MODIFIER_KEY;
        general.addEntry(entryBuilder.startKeyCodeField(Component.translatable("text.mbp.config.option.modifier_keybind"), km.getKey())
                .setDefaultValue(km.getDefaultKey())
                .setKeySaveConsumer(key -> {km.setKey(key);KeyMapping.resetMapping();Minecraft.getInstance().options.save();})
                .build());



        general.addEntry(entryBuilder.startIntField(Component.translatable("text.mbp.config.option.number_suggestions"), config.numberOfSuggestions)
                .setMin(3).setMax(100).setDefaultValue(6)
                .setTooltip(Component.translatable("text.mbp.config.option.number_suggestions.tooltip"))
                .setSaveConsumer(v -> config.numberOfSuggestions = v)
                .build());

        general.addEntry(entryBuilder.startIntField(Component.translatable("text.mbp.config.option.number_rings"), config.numberOfRings)
                .setMin(1).setMax(5).setDefaultValue(1)
                .setTooltip(Component.translatable("text.mbp.config.option.number_rings.tooltip"))
                .setSaveConsumer(v -> config.numberOfRings = v)
                .build());

        general.addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.mbp.config.option.prefer_full_cubes"), config.preferFullCubes)
                .setDefaultValue(true)
                .setTooltip(Component.translatable("text.mbp.config.option.prefer_full_cubes.tooltip"))
                .setSaveConsumer(v -> config.preferFullCubes = v)
                .build());

        general.addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.mbp.config.option.use_gradient"), config.useGradients)
                .setDefaultValue(true)
                .setSaveConsumer(v -> config.useGradients = v)
                .build());

        general.addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.mbp.config.option.creative_blocks"), config.creativeUsesAllBlocks)
                .setDefaultValue(true)
                .setSaveConsumer(v -> config.creativeUsesAllBlocks = v)
                .build());

        general.addEntry(entryBuilder.startDoubleField(Component.translatable("text.mbp.config.option.diversity"), config.diversity)
                .setMin(0).setMax(1).setDefaultValue(0.35)
                .setTooltip(Component.translatable("text.mbp.config.option.diversity.tooltip"))
                .setSaveConsumer(v -> config.diversity = v)
                .build());

        general.addEntry(entryBuilder.startDoubleField(Component.translatable("text.mbp.config.option.max_dissimilarity"), config.maxDissimilarity)
                .setMin(0.1).setMax(1.5).setDefaultValue(0.75)
                .setSaveConsumer(v -> config.maxDissimilarity = v)
                .build());

        general.addEntry(entryBuilder.startBooleanToggle(Component.translatable("text.mbp.config.option.show_logs"), config.showLogs)
                .setDefaultValue(false)
                .setSaveConsumer(v -> config.showLogs = v)
                .build());

        return builder.build();
    }
}
