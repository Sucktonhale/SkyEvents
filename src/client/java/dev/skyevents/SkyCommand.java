package dev.skyevents;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** Debug commands: /skyevent start <type> | stop | list | status | debug | time */
final class SkyCommand {
    private SkyCommand() {}

    static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("skyevent")
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("start")
                        .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("type", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SkyEventType.ids(), builder))
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "type");
                                    SkyEventType type = SkyEventType.byId(id);
                                    if (type == null) {
                                        ctx.getSource().sendFeedback(Component.literal("Unknown event: " + id + " " + SkyEventType.ids()));
                                        return 0;
                                    }
                                    SkyEventManager.forceStart(type);
                                    ctx.getSource().sendFeedback(Component.literal("Started: " + type.id));
                                    return 1;
                                })))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("stop")
                        .executes(ctx -> {
                            SkyEventManager.stopAll();
                            ctx.getSource().sendFeedback(Component.literal("Stopping all sky events"));
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("status")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.literal("Sky hook: " + SkyStateReflect.status() + " | time source: " + SkyConditions.timeSource()
                                    + " | tod: " + (net.minecraft.client.Minecraft.getInstance().level == null ? "-" : SkyConditions.timeOfDay(net.minecraft.client.Minecraft.getInstance().level))
                                    + " | daylight: " + (net.minecraft.client.Minecraft.getInstance().level == null ? "-" : SkyConditions.daylightInfo(net.minecraft.client.Minecraft.getInstance().level))));
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("debug")
                        .executes(ctx -> {
                            var level = net.minecraft.client.Minecraft.getInstance().level;
                            if (level == null) return 0;
                            for (String line : SkyEventManager.debugLines(level)) {
                                SkyEventsClient.LOGGER.info("debug: {}", line);
                                ctx.getSource().sendFeedback(Component.literal(line));
                            }
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("time")
                        .executes(ctx -> {
                            var level = net.minecraft.client.Minecraft.getInstance().level;
                            if (level == null) return 0;
                            int n = 0;
                            for (String line : SkyConditions.dumpTime(level)) {
                                SkyEventsClient.LOGGER.info("time: {}", line);
                                if (n++ < 40) ctx.getSource().sendFeedback(Component.literal(line));
                            }
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("list")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.literal("Active: " + SkyEventManager.activeIds()));
                            return 1;
                        })));
    }
}
