package com.amadeu.mundozantifly;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class AntiFlyJoinWarning {

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;

            server.execute(() -> {
                if (player.entityTags().contains(AntiFlyTracker.TAG_WARN_2)) {
                    player.sendSystemMessage(Component.literal(
                            "§4§l══════════════════════════════\n" +
                            "§4§l          AVISO FINAL\n" +
                            "§4§l══════════════════════════════\n\n" +
                            "§cNova detecção poderá resultar em punição pela administração.\n\n" +
                            "§eDesative quaisquer modificações proibidas.\n" +
                            "§7Se acredita que foi erro, fale com a administração."
                    ));
                    return;
                }

                if (player.entityTags().contains(AntiFlyTracker.TAG_WARN_1)) {
                    player.sendSystemMessage(Component.literal(
                            "§c══════════════════════════════\n" +
                            "§c     ADVERTÊNCIA ANTI-HACK\n" +
                            "§c══════════════════════════════\n\n" +
                            "§eFoi detectada movimentação suspeita.\n\n" +
                            "§eSe você utiliza hacks, remova-os.\n" +
                            "§7Caso seja erro, fale com a administração."
                    ));
                }
            });
        });

        System.out.println("[MundoZ AntiFly] Join warning registrado.");
    }
}
