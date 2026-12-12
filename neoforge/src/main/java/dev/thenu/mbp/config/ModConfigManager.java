package dev.thenu.mbp.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.fml.loading.FMLPaths;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;

public class ModConfigManager {
    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("KT's Multi Block Picker");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File CONFIG_FILE = new File(CONFIG_DIR.toFile(),
            "KTsMultiBlockPicker.json");

    public static ModConfig CONFIG = new ModConfig();

    public static void loadConfig() {
        if (CONFIG_FILE.exists()) {
            try (FileReader reader = new FileReader(CONFIG_FILE)) {
                CONFIG = GSON.fromJson(reader, ModConfig.class);
                if (CONFIG == null) {
                    CONFIG = new ModConfig();
                }
                if (CONFIG.modifierKey <= 0) {
                    CONFIG.modifierKey = InputConstants.KEY_LALT;
                }
            } catch (IOException | RuntimeException e) {
                System.err.println("Failed to load KT's Multi Block Picker's config: " + e.getMessage());
            }
        } else {
            saveConfig();
        }
    }

    public static void saveConfig() {
        CONFIG_FILE.getParentFile().mkdirs();

        try (FileWriter writer = new FileWriter(CONFIG_FILE)) {
            GSON.toJson(CONFIG, writer);
        } catch (IOException e) {
            System.err.println("Failed to save KT's Multi Block Picker's config: " + e.getMessage());
        }
    }
}
