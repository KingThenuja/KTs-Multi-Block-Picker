package dev.thenu.mbp.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.config.ModConfigManager;
import dev.thenu.mbp.core.picker.gradient.GradientManager;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.util.List;

@EventBusSubscriber(modid = "mbp", value = Dist.CLIENT)
public final class GradientCommands {

    private GradientCommands() {}

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("KtsMultiBlockPicker")
                        .then(Commands.literal("toggle").executes(context -> {
                            ModConfig config = ModConfigManager.CONFIG;
                            config.enableMod = !config.enableMod;
                            ModConfigManager.saveConfig();
                            sendMessage("Block wheel " + (config.enableMod ? "enabled" : "disabled") + ".");
                            return 1;
                        }))
                        .then(Commands.literal("gradient")
                                .then(Commands.literal("list").executes(context -> {
                                    var gradients = GradientManager.all();
                                    if (gradients.isEmpty()) {
                                        sendMessage("No gradients saved yet.");
                                    }
                                    gradients.forEach((name, blockIds) ->
                                            sendMessage(name + " (" + blockIds.size() + " blocks)"));
                                    return 1;
                                }))
                                .then(Commands.literal("save")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(context -> {
                                                    Minecraft minecraft = Minecraft.getInstance();
                                                    if (minecraft.player == null) {
                                                        return 0;
                                                    }
                                                    List<String> blockIds = GradientManager.fromHotbar(minecraft.player.getInventory());
                                                    if (blockIds.size() < 2) {
                                                        sendMessage("Put at least 2 blocks in your hotbar.");
                                                        return 0;
                                                    }
                                                    String name = StringArgumentType.getString(context, "name");
                                                    GradientManager.put(name, blockIds);
                                                    sendMessage("Saved '" + name + "' with " + blockIds.size() + " blocks.");
                                                    return 1;
                                                })))
                                .then(Commands.literal("auto")
                                        .executes(context -> auto("auto"))
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(context -> auto(StringArgumentType.getString(context, "name")))))
                                .then(Commands.literal("delete")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(context -> {
                                                    String name = StringArgumentType.getString(context, "name");
                                                    sendMessage(GradientManager.remove(name)
                                                            ? "Deleted '" + name + "'."
                                                            : "No gradient named '" + name + "'.");
                                                    return 1;
                                                })))
                                .then(Commands.literal("show")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(context -> {
                                                    String name = StringArgumentType.getString(context, "name");
                                                    List<String> blockIds = GradientManager.all().get(name);
                                                    sendMessage(blockIds == null
                                                            ? "No gradient named '" + name + "'."
                                                            : String.join("  >  ", blockIds));
                                                    return 1;
                                                }))))
        );
    }

    private static int auto(String gradientName) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return 0;
        }
        List<String> blockIds = GradientManager.autoFromInventory(minecraft.player.getInventory());
        if (blockIds.size() < 2) {
            sendMessage("Need at least 2 full-block types in your inventory.");
            return 0;
        }
        GradientManager.put(gradientName, blockIds);
        sendMessage("Built '" + gradientName + "': " + String.join("  >  ", blockIds));
        return 1;
    }

    private static void sendMessage(String message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.literal("[BlockWheel] " + message));
        }
    }
}
