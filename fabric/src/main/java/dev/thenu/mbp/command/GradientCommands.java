package dev.thenu.mbp.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.config.ModConfigManager;
import dev.thenu.mbp.core.picker.gradient.GradientManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class GradientCommands {

    private GradientCommands() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal("KtsMultiBlockPicker")
                        .then(ClientCommands.literal("toggle").executes(ctx -> {
                            ModConfig cfg = ModConfigManager.CONFIG;
                            cfg.enableMod = !cfg.enableMod;
                            ModConfigManager.saveConfig();
                            say("Block wheel " + (cfg.enableMod ? "enabled" : "disabled") + ".");
                            return 1;
                        }))
                        .then(ClientCommands.literal("gradient")
                                .then(ClientCommands.literal("list").executes(ctx -> {
                                    var all = GradientManager.all();
                                    if (all.isEmpty()) say("No gradients saved yet.");
                                    all.forEach((k, v) -> say(k + " (" + v.size() + " blocks)"));
                                    return 1;
                                }))
                                .then(ClientCommands.literal("save")
                                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> {
                                                    var mc = Minecraft.getInstance();
                                                    if (mc.player == null) return 0;
                                                    List<String> ids = GradientManager.fromHotbar(mc.player.getInventory());
                                                    if (ids.size() < 2) { say("Put at least 2 blocks in your hotbar."); return 0; }
                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    GradientManager.put(name, ids);
                                                    say("Saved '" + name + "' with " + ids.size() + " blocks.");
                                                    return 1;
                                                })))
                                .then(ClientCommands.literal("auto")
                                        .executes(ctx -> auto("auto"))
                                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> auto(StringArgumentType.getString(ctx, "name")))))
                                .then(ClientCommands.literal("delete")
                                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> {
                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    say(GradientManager.remove(name) ? "Deleted '" + name + "'." : "No gradient named '" + name + "'.");
                                                    return 1;
                                                })))
                                .then(ClientCommands.literal("show")
                                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> {
                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    List<String> ids = GradientManager.all().get(name);
                                                    say(ids == null ? "No gradient named '" + name + "'." : String.join("  >  ", ids));
                                                    return 1;
                                                })))
                        )
                )
        );
    }

    private static int auto(String name) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        List<String> ids = GradientManager.autoFromInventory(mc.player.getInventory());
        if (ids.size() < 2) { say("Need at least 2 full-block types in your inventory."); return 0; }
        GradientManager.put(name, ids);
        say("Built '" + name + "': " + String.join("  >  ", ids));
        return 1;
    }

    private static void say(String msg) {
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[KtsMultiBlockPicker] " + msg));
    }
}