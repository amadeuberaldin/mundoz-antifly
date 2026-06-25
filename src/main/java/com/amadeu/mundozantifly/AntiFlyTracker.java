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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AntiFlyTracker {

    public static final String TAG_WARN_1 = "mundoz_antifly_warn1";
    public static final String TAG_WARN_2 = "mundoz_antifly_warn2";

    private static final int GRACE_TICKS_AFTER_JOIN = 120;
    private static final int GRACE_TICKS_AFTER_DAMAGE = 30;
    private static final int GRACE_TICKS_AFTER_VEHICLE_CHANGE = 30;
    private static final int PUNISH_SUSPICION = 100;

    private static final double SPEED_LIMIT_PER_TICK = 0.85;
    private static final int SPEED_REQUIRED_TICKS = 6;

    /*
     * NoFall: valor alto de propósito.
     * Quedas pequenas e médias não entram na checagem.
     */
    private static final double NO_FALL_MIN_DISTANCE = 12.0;

    private static final Map<UUID, PlayerData> DATA = new HashMap<>();

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(AntiFlyTracker::tick);
        System.out.println("[MundoZ AntiFly] Tracker registrado.");
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            checkPlayer(server, player);
        }
    }

    private static void checkPlayer(MinecraftServer server, ServerPlayer player) {
        PlayerData data = DATA.computeIfAbsent(player.getUUID(), uuid -> new PlayerData(player));

        data.ticksAlive++;

        Entity vehicle = player.getVehicle();
        boolean vehicleChanged = data.lastVehicleId != getVehicleId(vehicle);

        if (vehicleChanged) {
            data.graceTicks = Math.max(data.graceTicks, GRACE_TICKS_AFTER_VEHICLE_CHANGE);
            data.vehicleHoverTicks = 0;
            data.airTicks = 0;
            data.speedTicks = 0;
            data.resetFallTracking();
        }

        data.lastVehicleId = getVehicleId(vehicle);

        if (player.hurtTime > 0) {
            data.graceTicks = Math.max(data.graceTicks, GRACE_TICKS_AFTER_DAMAGE);
        }

        String currentDimension = player.level().dimension().identifier().toString();

        if (!data.lastDimension.equals(currentDimension)) {
            data.graceTicks = Math.max(data.graceTicks, GRACE_TICKS_AFTER_DAMAGE);
            data.airTicks = 0;
            data.vehicleHoverTicks = 0;
            data.speedTicks = 0;
            data.resetFallTracking();
        }

        if (data.graceTicks > 0) {
            data.graceTicks--;
        }

        if (shouldIgnore(player, data)) {
            data.reset(player);
            return;
        }

        Vec3 currentPos = player.position();
        Vec3 delta = currentPos.subtract(data.lastPosition);
        boolean onGround = player.onGround();
        boolean hasSupport = hasCollisionBelow(player);
        boolean inLegitBlock = isInLegitBlock(player);
        boolean speedExempt = isSpeedExempt(player);
        double horizontalDistance = Math.sqrt(delta.x * delta.x + delta.z * delta.z);

        String reason = null;
        int add = 0;

        if (vehicle != null) {
            data.speedTicks = 0;
            data.resetFallTracking();

            VehicleCheckResult result = checkVehicle(vehicle, data);

            if (result.suspicious) {
                reason = result.reason;
                add = result.suspicion;
            } else {
                reduceSuspicion(data, 1);
            }
        } else {
            if (!speedExempt && (onGround || hasSupport)) {
                if (horizontalDistance > SPEED_LIMIT_PER_TICK) {
                    data.speedTicks++;

                    if (data.speedTicks >= SPEED_REQUIRED_TICKS) {
                        reason = "SPEED_GROUND";
                        add = Math.max(add, 4);
                    }
                } else {
                    data.speedTicks = 0;
                }
            } else {
                data.speedTicks = 0;
            }

            if (!onGround && !hasSupport && !inLegitBlock) {
                data.airTicks++;

                if (delta.y < -0.03) {
                    data.maxFallDistance = Math.max(data.maxFallDistance, player.fallDistance);
                    data.wasFalling = true;
                }

                boolean hovering =
                        Math.abs(delta.y) < 0.015 &&
                        Math.abs(player.getDeltaMovement().y) < 0.035;

                boolean ascending =
                        delta.y > 0.13 &&
                        player.getDeltaMovement().y > 0.08 &&
                        data.airTicks > 8;

                boolean impossibleSlowFall =
                        player.fallDistance > 10.0f &&
                        delta.y > -0.035 &&
                        !player.hasEffect(MobEffects.SLOW_FALLING);

                if (hovering && data.airTicks >= 25) {
                    reason = "PLAYER_HOVER";
                    add = Math.max(add, 5);
                }

                if (ascending) {
                    reason = "AIR_ASCEND";
                    add = Math.max(add, 10);
                }

                if (impossibleSlowFall && data.airTicks >= 20) {
                    reason = "SLOW_FALL_IMPOSSIBLE";
                    add = Math.max(add, 8);
                }
            } else {
                if (data.wasFalling && data.maxFallDistance >= NO_FALL_MIN_DISTANCE) {
                    if (!hasNoFallProtection(player)) {
                        reason = "NO_FALL_SUSPECT";
                        add = Math.max(add, 3);
                    }
                }

                data.airTicks = 0;
                data.resetFallTracking();
                reduceSuspicion(data, 3);
            }
        }

        if (reason != null && data.graceTicks == 0) {
            addSuspicion(server, player, data, reason, add);
        }

        data.lastPosition = currentPos;
        data.lastDimension = currentDimension;
    }

    private static VehicleCheckResult checkVehicle(Entity vehicle, PlayerData data) {
        if (vehicle.isInWater() || vehicle.isInLava()) {
            data.vehicleHoverTicks = 0;
            return VehicleCheckResult.legit();
        }

        if (vehicle.onGround() || hasCollisionBelow(vehicle)) {
            data.vehicleHoverTicks = 0;
            return VehicleCheckResult.legit();
        }

        Vec3 motion = vehicle.getDeltaMovement();

        boolean falling =
                motion.y < -0.003 ||
                vehicle.fallDistance > 0.25f;

        if (falling) {
            data.vehicleHoverTicks = 0;
            return VehicleCheckResult.legit();
        }

        boolean nearlyStillVertically = Math.abs(motion.y) < 0.015;
        boolean movingHorizontally = motion.horizontalDistanceSqr() > 0.0064;

        if (nearlyStillVertically && movingHorizontally) {
            data.vehicleHoverTicks++;

            if (data.vehicleHoverTicks >= 20) {
                return VehicleCheckResult.suspicious("VEHICLE_AIR_MOVE", 6);
            }
        } else {
            data.vehicleHoverTicks = 0;
        }

        return VehicleCheckResult.legit();
    }

    private static boolean shouldIgnore(ServerPlayer player, PlayerData data) {
        if (data.ticksAlive < GRACE_TICKS_AFTER_JOIN) return true;
        if (data.graceTicks > 0) return true;

        if (player.isCreative()) return true;
        if (player.isSpectator()) return true;
        if (player.getAbilities().flying) return true;
        if (player.isFallFlying()) return true;

        if (player.isInWater()) return true;
        if (player.isInLava()) return true;
        if (player.onClimbable()) return true;

        if (player.hasEffect(MobEffects.SLOW_FALLING)) return true;
        if (player.hasEffect(MobEffects.LEVITATION)) return true;

        return false;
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

    private static boolean isSpeedExempt(ServerPlayer player) {
        if (player.isInWater() || player.isInLava() || player.onClimbable()) {
            return true;
        }

        BlockPos pos = player.blockPosition();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 0; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockState state = player.level().getBlockState(pos.offset(dx, dy, dz));

                    if (state.is(Blocks.ICE)
                            || state.is(Blocks.PACKED_ICE)
                            || state.is(Blocks.BLUE_ICE)
                            || state.is(Blocks.SOUL_SAND)
                            || state.is(Blocks.HONEY_BLOCK)
                            || state.is(Blocks.SLIME_BLOCK)
                            || state.is(Blocks.COBWEB)
                            || state.is(Blocks.POWDER_SNOW)
                            || state.is(Blocks.SCAFFOLDING)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean hasNoFallProtection(ServerPlayer player) {
        if (player.isInWater()
                || player.isInLava()
                || player.onClimbable()
                || player.isFallFlying()
                || player.hasEffect(MobEffects.SLOW_FALLING)) {
            return true;
        }

        BlockPos pos = player.blockPosition();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -2; dy <= 0; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockState state = player.level().getBlockState(pos.offset(dx, dy, dz));

                    if (state.is(Blocks.WATER)
                            || state.is(Blocks.LAVA)
                            || state.is(Blocks.SLIME_BLOCK)
                            || state.is(Blocks.HAY_BLOCK)
                            || state.is(Blocks.POWDER_SNOW)
                            || state.is(Blocks.COBWEB)
                            || state.is(Blocks.LADDER)
                            || state.is(Blocks.VINE)
                            || state.is(Blocks.WEEPING_VINES)
                            || state.is(Blocks.TWISTING_VINES)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean hasCollisionBelow(Entity entity) {
        AABB below = entity.getBoundingBox().move(0.0, -0.08, 0.0);
        return !entity.level().noCollision(entity, below);
    }

    private static int getVehicleId(Entity vehicle) {
        return vehicle == null ? -1 : vehicle.getId();
    }

    private static void addSuspicion(
            MinecraftServer server,
            ServerPlayer player,
            PlayerData data,
            String reason,
            int add
    ) {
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
            data.vehicleHoverTicks = 0;
            data.speedTicks = 0;
            data.resetFallTracking();
        }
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
        public int vehicleHoverTicks = 0;
        public int speedTicks = 0;
        public int ticksAlive = 0;
        public int graceTicks = 0;
        public int lastVehicleId = -1;

        public boolean wasFalling = false;
        public double maxFallDistance = 0.0;

        public Vec3 lastPosition;
        public String lastDimension;

        public String lastReason = "NONE";
        public int lastX = 0;
        public int lastYInt = 0;
        public int lastZ = 0;

        public PlayerData(ServerPlayer player) {
            this.lastPosition = player.position();
            this.lastDimension = player.level().dimension().identifier().toString();
        }

        public void resetFallTracking() {
            this.wasFalling = false;
            this.maxFallDistance = 0.0;
        }

        public void reset(ServerPlayer player) {
            this.lastPosition = player.position();
            this.lastDimension = player.level().dimension().identifier().toString();
            this.airTicks = 0;
            this.vehicleHoverTicks = 0;
            this.speedTicks = 0;
            this.resetFallTracking();
            this.suspicion = Math.max(0, this.suspicion - 2);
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
