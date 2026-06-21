package com.amadeu.mundozantifly;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

public class AntiFlyCommands {

    public static void register() {
        CommandRegistrationCallback.EVENT
                .register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
        System.out.println("[MundoZ AntiFly] Comandos registrados.");
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("antifly")
                        .requires(source -> {
                            try {
                                ServerPlayer player = source.getPlayerOrException();
                                return source.getServer().getPlayerList().isOp(new NameAndId(player.getGameProfile()));
                            } catch (Exception e) {
                                return true;
                            }
                        })

                        .then(Commands.literal("status")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            ServerPlayer target = EntityArgument.getPlayer(context, "player");
                                            AntiFlyTracker.PlayerData data = AntiFlyTracker.getData(target.getUUID());

                                            boolean warn1 = target.entityTags().contains(AntiFlyTracker.TAG_WARN_1);
                                            boolean warn2 = target.entityTags().contains(AntiFlyTracker.TAG_WARN_2);

                                            final String warn = warn2 ? "2" : warn1 ? "1" : "nenhuma";

                                            if (data == null) {
                                                context.getSource().sendSuccess(() -> Component.literal(
                                                        "§e[AntiFly] " + target.getName().getString() + "\n" +
                                                                "§7Advertência: §f" + warn + "\n" +
                                                                "§7Sem dados de suspeita nesta sessão."),
                                                        false);
                                                return 1;
                                            }

                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "§e[AntiFly] " + target.getName().getString() + "\n" +
                                                            "§7Advertência: §f" + warn + "\n" +
                                                            "§7Suspeita atual: §f" + data.suspicion + "\n" +
                                                            "§7Air ticks: §f" + data.airTicks + "\n" +
                                                            "§7Último motivo: §f" + data.lastReason + "\n" +
                                                            "§7Última posição: §f" + data.lastX + " " + data.lastYInt
                                                            + " " + data.lastZ + "\n" +
                                                            "§7Dimensão: §f" + data.lastDimension),
                                                    false);

                                            return 1;
                                        })))

                        .then(Commands.literal("clear")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            ServerPlayer target = EntityArgument.getPlayer(context, "player");

                                            target.removeTag(AntiFlyTracker.TAG_WARN_1);
                                            target.removeTag(AntiFlyTracker.TAG_WARN_2);

                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "§a[AntiFly] Advertências removidas de "
                                                            + target.getName().getString()),
                                                    true);

                                            return 1;
                                        })))

                        .then(Commands.literal("list")
                                .executes(context -> {
                                    StringBuilder builder = new StringBuilder();
                                    builder.append("§e[AntiFly] Jogadores advertidos online:\n");

                                    int count = 0;

                                    for (ServerPlayer player : context.getSource().getServer().getPlayerList()
                                            .getPlayers()) {
                                        boolean warn1 = player.entityTags().contains(AntiFlyTracker.TAG_WARN_1);
                                        boolean warn2 = player.entityTags().contains(AntiFlyTracker.TAG_WARN_2);

                                        if (!warn1 && !warn2) {
                                            continue;
                                        }

                                        count++;

                                        builder.append("§7- §f")
                                                .append(player.getName().getString())
                                                .append(" §7warn=")
                                                .append(warn2 ? "2" : "1")
                                                .append("\n");
                                    }

                                    if (count == 0) {
                                        builder.append("§aNenhum jogador advertido online.");
                                    }

                                    context.getSource().sendSuccess(() -> Component.literal(builder.toString()), false);
                                    return 1;
                                })));
    }
}
