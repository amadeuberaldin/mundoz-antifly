package com.amadeu.mundozantifly;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AntiFlyTracker {

    public static final String TAG_WARN_1 = "mundoz_antifly_warn1";
    public static final String TAG_WARN_2 = "mundoz_antifly_warn2";

    private static final int CHECK_INTERVAL_TICKS = 5;
    private static final int GRACE_TICKS_AFTER_JOIN = 120;
    private static final int PUNISH_SUSPICION = 100;

    private static final Map<UUID, PlayerData> DATA = new HashMap<>();
    private static int tickCounter = 0;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(AntiFlyTracker::tick);
        System.out.println("[MundoZ AntiFly] Tracker registrado.");
    }

    private static void tick(MinecraftServer server) {
        tickCounter++;

        if (tickCounter % CHECK_INTERVAL_TICKS != 0) {
            return;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            checkPlayer(server, player);
        }
    }

    private static void checkPlayer(MinecraftServer server, ServerPlayer player) {
        PlayerData data = DATA.computeIfAbsent(player.getUUID(), uuid -> new PlayerData(player.getY()));

        data.ticksAlive += CHECK_INTERVAL_TICKS;

        if (shouldIgnore(player, data)) {
            data.reset(player.getY());
            return;
        }

        double currentY = player.getY();
        double dy = currentY - data.lastY;
        Vec3 motion = player.getDeltaMovement();

        boolean onGround = player.onGround();
        boolean nearSupport = hasNearbySupport(player);
        boolean inLegitBlock = isInLegitBlock(player);

        String reason = null;
        int add = 0;

        Entity vehicle = player.getVehicle();

        if (vehicle != null) {
            VehicleCheckResult result = checkVehicle(player, vehicle);

            if (result.suspicious) {
                reason = result.reason;
                add = result.suspicion;
            } else {
                reduceSuspicion(data, 4);
                data.lastY = currentY;
                return;
            }
        } else {
            if (!onGround && !nearSupport && !inLegitBlock) {
                data.airTicks += CHECK_INTERVAL_TICKS;

                boolean almostFloating = Math.abs(dy) < 0.015 && Math.abs(motion.y) < 0.04;
                boolean slowFallImpossible = player.fallDistance > 8.0f && motion.y > -0.08;
                boolean ascendingImpossible = dy > 0.12 && motion.y > 0.08;

                if (almostFloating && data.airTicks >= 30) {
                    reason = "PLAYER_HOVER";
                    add = 8;
                }

                if (slowFallImpossible && data.airTicks >= 20) {
                    reason = "SLOW_FALL_IMPOSSIBLE";
                    add = Math.max(add, 12);
                }

                if (ascendingImpossible && data.airTicks >= 10) {
                    reason = "AIR_ASCEND";
                    add = Math.max(add, 15);
                }
            } else {
                data.airTicks = 0;
                reduceSuspicion(data, 6);
            }
        }

        if (reason != null) {
            data.suspicion += add;
            data.lastReason = reason;
            data.lastX = player.getBlockX();
            data.lastYInt = player.getBlockY();
            data.lastZ = player.getBlockZ();
            data.lastDimension = player.level().dimension().identifier().toString();

            System.out.println("[MundoZ AntiFly] " + player.getName().getString()
                    + " suspeita=" + data.suspicion
                    + " motivo=" + reason
                    + " pos=" + data.lastX + " " + data.lastYInt + " " + data.lastZ
                    + " dim=" + data.lastDimension);

            if (data.suspicion >= PUNISH_SUSPICION) {
                punish(server, player, data);
                data.suspicion = 0;
                data.airTicks = 0;
            }
        }

        data.lastY = currentY;
    }

    private static boolean shouldIgnore(ServerPlayer player, PlayerData data) {
        if (data.ticksAlive < GRACE_TICKS_AFTER_JOIN)
            return true;

        if (player.isCreative())
            return true;
        if (player.isSpectator())
            return true;
        if (player.getAbilities().flying)
            return true;
        if (player.isFallFlying())
            return true;

        if (player.isInWater())
            return true;
        if (player.isInLava())
            return true;
        if (player.onClimbable())
            return true;

        if (player.hasEffect(MobEffects.SLOW_FALLING))
            return true;
        if (player.hasEffect(MobEffects.LEVITATION))
            return true;

        return false;
    }

    private static VehicleCheckResult checkVehicle(ServerPlayer player, Entity vehicle) {
        if (vehicle.isInWater()) {
            return VehicleCheckResult.legit();
        }

        boolean vehicleOnGround = vehicle.onGround();
        boolean nearSupport = hasNearbySupport(vehicle);
        boolean falling = vehicle.getDeltaMovement().y < -0.005
                || vehicle.fallDistance > 0.5f
                || player.fallDistance > 0.5f;
        boolean almostFloating = Math.abs(vehicle.getDeltaMovement().y) < 0.025;
        boolean movingHorizontal = vehicle.getDeltaMovement().horizontalDistanceSqr() > 0.01;

        if (vehicleOnGround || nearSupport || falling) {
            return VehicleCheckResult.legit();
        }

        if (almostFloating && movingHorizontal) {
            return VehicleCheckResult.suspicious("VEHICLE_AIR_MOVE", 18);
        }

        if (almostFloating) {
            return VehicleCheckResult.suspicious("VEHICLE_AIR_FLOAT", 12);
        }
        /*
        if (player.fallDistance > 8.0f && vehicle.getDeltaMovement().y > -0.08) {
            return VehicleCheckResult.suspicious("VEHICLE_SLOW_FALL", 15);
        }
        */
        return VehicleCheckResult.legit();
    }

    private static boolean isInLegitBlock(ServerPlayer player) {
        BlockPos pos = player.blockPosition();
        BlockState state = player.level().getBlockState(pos);

        return state.is(Blocks.COBWEB)
                || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.SCAFFOLDING)
                || state.is(Blocks.LADDER)
                || state.is(Blocks.VINE)
                || state.is(Blocks.WEEPING_VINES)
                || state.is(Blocks.TWISTING_VINES);
    }

    private static boolean hasNearbySupport(Entity entity) {
        BlockPos base = entity.blockPosition();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -2; dy <= 0; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos pos = base.offset(dx, dy, dz);
                    BlockState state = entity.level().getBlockState(pos);

                    if (!state.isAir() && !state.getCollisionShape(entity.level(), pos).isEmpty()) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static void punish(MinecraftServer server, ServerPlayer player, PlayerData data) {
        String name = player.getName().getString();

        if (!player.entityTags().contains(TAG_WARN_1) && !player.entityTags().contains(TAG_WARN_2)) {
            player.addTag(TAG_WARN_1);

            broadcast(server, "§6[AntiHack] §e" + name
                    + " §6foi removido do servidor por suspeita de movimentação ilegal. §7Motivo: " + data.lastReason);

            player.connection.disconnect(Component.literal(
                    "§cUso de hack é proibido no MundoZ.\n\n" +
                            "§eVocê foi kickado por suspeita de movimentação ilegal.\n" +
                            "§7Motivo: " + data.lastReason + "\n\n" +
                            "§7Se isso foi erro, fale com a administração."));
            return;
        }

        if (player.entityTags().contains(TAG_WARN_1) && !player.entityTags().contains(TAG_WARN_2)) {
            player.removeTag(TAG_WARN_1);
            player.addTag(TAG_WARN_2);

            broadcast(server, "§6[AntiHack] §e" + name
                    + " §6recebeu um §cAVISO FINAL §6por suspeita de hack. §7Motivo: " + data.lastReason);

            player.connection.disconnect(Component.literal(
                    "§4§lAVISO FINAL\n\n" +
                            "§cNova detecção poderá resultar em punição administrativa.\n" +
                            "§7Motivo: " + data.lastReason + "\n\n" +
                            "§7Se isso foi erro, fale com a administração."));
            return;
        }

        broadcast(server, "§4[AntiHack] §e" + name + " §4foi removido novamente por suspeita de hack. §7Motivo: "
                + data.lastReason + " §4A administração deve revisar este caso.");

        player.connection.disconnect(Component.literal(
                "§cMovimentação ilegal detectada novamente.\n\n" +
                        "§7Motivo: " + data.lastReason + "\n" +
                        "§7A administração irá revisar este caso."));
    }

    private static void broadcast(MinecraftServer server, String message) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(message), false);
    }

    private static void reduceSuspicion(PlayerData data, int amount) {
        data.suspicion = Math.max(0, data.suspicion - amount);
    }

    public static PlayerData getData(UUID uuid) {
        return DATA.get(uuid);
    }

    public static class PlayerData {
        public int suspicion = 0;
        public int airTicks = 0;
        public int ticksAlive = 0;

        public double lastY;

        public String lastReason = "NONE";
        public int lastX = 0;
        public int lastYInt = 0;
        public int lastZ = 0;
        public String lastDimension = "unknown";

        public PlayerData(double y) {
            this.lastY = y;
        }

        public void reset(double y) {
            this.lastY = y;
            this.airTicks = 0;
            reduce();
        }

        private void reduce() {
            this.suspicion = Math.max(0, this.suspicion - 4);
        }
    }

    private static class VehicleCheckResult {
        final boolean suspicious;
        final String reason;
        final int suspicion;

        private VehicleCheckResult(boolean suspicious, String reason, int suspicion) {
            this.suspicious = suspicious;
            this.reason = reason;
            this.suspicion = suspicion;
        }

        static VehicleCheckResult legit() {
            return new VehicleCheckResult(false, "LEGIT", 0);
        }

        static VehicleCheckResult suspicious(String reason, int suspicion) {
            return new VehicleCheckResult(true, reason, suspicion);
        }
    }
}
