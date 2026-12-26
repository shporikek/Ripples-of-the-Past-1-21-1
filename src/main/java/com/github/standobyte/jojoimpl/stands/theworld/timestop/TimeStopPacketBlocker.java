package com.github.standobyte.jojoimpl.stands.theworld.timestop;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public class TimeStopPacketBlocker {
    private static final Map<UUID, Set<BlockPos>> PENDING_BLOCK_UPDATES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<UUID, Set<Integer>> PENDING_REMOVED_ENTITIES = Collections.synchronizedMap(new WeakHashMap<>());

    public static boolean isBlindedByTimeStop(ServerPlayer player) {
        return TimeStopEffect.getIsInsideTimeStop(player)
                && !TimeStopEffect.getCanSeeInTimeStopVar(player);
    }

    public static boolean shouldBlockPacket(ServerPlayer player, Packet<?> packet) {
        if (!isBlindedByTimeStop(player)) {
            return false;
        }

        if (packet instanceof ClientboundBlockUpdatePacket blockPacket) {
            recordBlockUpdate(player, blockPacket.getPos());
            return true;
        }

        if (packet instanceof ClientboundSectionBlocksUpdatePacket sectionPacket) {
            sectionPacket.runUpdates((pos, state) -> recordBlockUpdate(player, pos.immutable()));
            return true;
        }

        if (packet instanceof ClientboundBlockEventPacket eventPacket) {
            recordBlockUpdate(player, eventPacket.getPos());
            return true;
        }

        if (packet instanceof ClientboundRemoveEntitiesPacket removePacket) {
            Set<Integer> removed = PENDING_REMOVED_ENTITIES
                    .computeIfAbsent(player.getUUID(), k -> Collections.synchronizedSet(new HashSet<>()));
            removed.addAll(removePacket.getEntityIds());
            return true;
        }

        if (packet instanceof ClientboundSetHealthPacket) {
            return true;
        }

        if (packet instanceof ClientboundMoveEntityPacket
                || packet instanceof ClientboundTeleportEntityPacket
                || packet instanceof ClientboundSetEntityMotionPacket
                || packet instanceof ClientboundRotateHeadPacket) {
            return true;
        }

        if (packet instanceof ClientboundAddEntityPacket
                || packet instanceof ClientboundAnimatePacket
                || packet instanceof ClientboundSetEquipmentPacket
                || packet instanceof ClientboundLevelParticlesPacket
                || packet instanceof ClientboundDamageEventPacket
                || packet instanceof ClientboundHurtAnimationPacket) {
            return true;
        }

        if (packet instanceof ClientboundSetEntityDataPacket) {
            return true;
        }

        if (packet instanceof ClientboundSoundPacket || packet instanceof ClientboundSoundEntityPacket) {
            return true;
        }

        return false;
    }

    private static void recordBlockUpdate(ServerPlayer player, BlockPos pos) {
        PENDING_BLOCK_UPDATES
                .computeIfAbsent(player.getUUID(), k -> Collections.synchronizedSet(new HashSet<>()))
                .add(pos.immutable());
    }

    public static void resyncPlayerWorld(ServerPlayer player) {
        ServerLevel level = player.serverLevel();

        Set<BlockPos> missedBlocks = PENDING_BLOCK_UPDATES.remove(player.getUUID());
        if (missedBlocks != null) {
            synchronized (missedBlocks) {
                for (BlockPos pos : missedBlocks) {
                    if (level.isLoaded(pos)) {
                        player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
                    }
                }
            }
        }

        Set<Integer> removedIds = PENDING_REMOVED_ENTITIES.remove(player.getUUID());
        if (removedIds != null && !removedIds.isEmpty()) {
            synchronized (removedIds) {
                player.connection.send(new ClientboundRemoveEntitiesPacket(new IntArrayList(removedIds)));
            }
        }

        player.connection.send(new ClientboundSetHealthPacket(
                player.getHealth(),
                player.getFoodData().getFoodLevel(),
                player.getFoodData().getSaturationLevel()
        ));

        if (player.getEntityData().getNonDefaultValues() != null) {
            player.connection.send(new ClientboundSetEntityDataPacket(
                    player.getId(),
                    player.getEntityData().getNonDefaultValues()
            ));
        }

        double radius = TimeStopEffect.CHUNK_RANGE * 16.0;
        AABB searchBox = player.getBoundingBox().inflate(radius);
        List<Entity> entities = level.getEntities(player, searchBox);

        for (Entity entity : entities) {
            player.connection.send(new ClientboundTeleportEntityPacket(entity));
            player.connection.send(new ClientboundRotateHeadPacket(entity, (byte) ((entity.getYHeadRot() * 256.0F) / 360.0F)));
            if (entity.getEntityData().getNonDefaultValues() != null) {
                player.connection.send(new ClientboundSetEntityDataPacket(entity.getId(), entity.getEntityData().getNonDefaultValues()));
            }
        }
    }
}
