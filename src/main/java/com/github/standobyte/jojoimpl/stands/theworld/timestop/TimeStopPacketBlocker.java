package com.github.standobyte.jojoimpl.stands.theworld.timestop;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import com.github.standobyte.jojo.core.JojoMod;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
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
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public class TimeStopPacketBlocker {
    private static final Map<UUID, Set<BlockPos>> PENDING_BLOCK_UPDATES = Collections.synchronizedMap(new WeakHashMap<>());

    public static boolean isBlindedByTimeStop(ServerPlayer player) {
        return TimeStopEffect.getIsInsideTimeStop(player)
                && !TimeStopEffect.getCanSeeInTimeStopVar(player);
    }

    public static boolean shouldBlockPacket(ServerPlayer player, Packet<?> packet) {
        if (!isBlindedByTimeStop(player)) {
            return false;
        }

        if (packet instanceof ClientboundCustomPayloadPacket customPacket) {
            String namespace = customPacket.payload().type().id().getNamespace();
            String path = customPacket.payload().type().id().getPath();
            if (namespace.equals(JojoMod.MOD_ID)) {
                if (path.contains("time_stop") || path.contains("synched_data") || path.contains("entity_variables")) {
                    return false;
                }
                return true;
            }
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

        if (packet instanceof ClientboundMoveEntityPacket
                || packet instanceof ClientboundTeleportEntityPacket
                || packet instanceof ClientboundSetEntityMotionPacket
                || packet instanceof ClientboundRotateHeadPacket) {
            return true;
        }

        if (packet instanceof ClientboundAddEntityPacket
                || packet instanceof ClientboundRemoveEntitiesPacket
                || packet instanceof ClientboundAnimatePacket
                || packet instanceof ClientboundSetEquipmentPacket
                || packet instanceof ClientboundLevelParticlesPacket
                || packet instanceof ClientboundDamageEventPacket
                || packet instanceof ClientboundHurtAnimationPacket) {
            return true;
        }

        if (packet instanceof ClientboundSetEntityDataPacket dataPacket) {
            return dataPacket.id() != player.getId();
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
