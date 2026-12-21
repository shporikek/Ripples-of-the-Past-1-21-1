package com.github.standobyte.jojo.network.c2s;

import com.github.standobyte.jojo.PacketsRegister;
import com.github.standobyte.jojo.network.s2c.TrAimTargetPacket;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInstance;
import com.github.standobyte.jojo.powersystem.entityaction.LivingComponentAction;
import com.github.standobyte.jojo.powersystem.standpower.StandUtil;
import com.github.standobyte.jojo.powersystem.standpower.entity.StandEntity;
import com.github.standobyte.jojo.subsystems.target.ActionTarget;
import com.github.standobyte.jojo.subsystems.target.ActionTargetAim;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClAimTargetPacket implements CustomPacketPayload {
	private final ActionTarget target;
	private final PacketType entityType;
	private final int actionId;
	
	public ClAimTargetPacket(ActionTarget target, PacketType entityType) {
		this(target, entityType, 0);
	}
	
	public ClAimTargetPacket(ActionTarget target, PacketType entityType, int actionId) {
		this.target = target;
		this.entityType = entityType;
		this.actionId = actionId;
	}
	
	public enum PacketType {
		PLAYER_ACTION,
		STAND_ACTION,
		PLAYER_AIM_TARGET,
		STAND_IDLE_AIM_TARGET
	}

	
	
	private static CustomPacketPayload.Type<ClAimTargetPacket> type;
	
	public static class Handler implements PacketsRegister.PacketOGHandler<ClAimTargetPacket> {
		
		public Handler(ResourceLocation packetId) { 
			type = new CustomPacketPayload.Type<>(packetId);
		}

		@Override
		public Type<ClAimTargetPacket> type() {
			return type;
		}

		@Override
		public void encode(ClAimTargetPacket packet, RegistryFriendlyByteBuf buf) {
			ActionTarget.STREAM_CODEC_UNRESOLVED_ENTITY_ID.encode(buf, packet.target);
			buf.writeEnum(packet.entityType);
			buf.writeVarInt(packet.actionId);
		}

		@Override
		public ClAimTargetPacket decode(RegistryFriendlyByteBuf buf) {
			return new ClAimTargetPacket(
					ActionTarget.STREAM_CODEC_UNRESOLVED_ENTITY_ID.decode(buf), 
					buf.readEnum(PacketType.class),
					buf.readVarInt());
		}

		@Override
		public void handle(ClAimTargetPacket payload, IPayloadContext context) {
			Player player = context.player();
			ActionTarget target = payload.target.resolveEntityId(player.level());
			switch (payload.entityType) {
				case PLAYER_ACTION -> {
					EntityActionInstance action = LivingComponentAction.getCurEntityAction(player);
					if (action != null) {
						action.__receiveClientAimTargetMidAction(target);
					}
				}
				case STAND_ACTION -> {
					StandEntity stand = StandUtil.getSummonedStand(player);
					EntityActionInstance action = stand != null ? LivingComponentAction.getCurEntityAction(stand) : null;
					if (action != null) {
						action.__receiveClientAimTargetMidAction(target);
					}
				}
				case PLAYER_AIM_TARGET -> {
					ActionTargetAim targetHolder = ActionTargetAim.getTargetFromClient(player);
					targetHolder.setTarget(target);
					if (targetHolder.checkDirty()) {
						PacketDistributor.sendToPlayersTrackingEntity(player, new TrAimTargetPacket(
								player.getId(), target, TrAimTargetPacket.PacketType.GENERIC_AIM_TARGET));
					}
				}
				case STAND_IDLE_AIM_TARGET -> {
					StandEntity stand = StandUtil.getSummonedStand(player);
					if (stand != null) {
						ActionTargetAim targetHolder = ActionTargetAim.getTargetFromClient(stand);
						targetHolder.setTarget(target);
						if (targetHolder.checkDirty()) {
							PacketDistributor.sendToPlayersTrackingEntity(player, new TrAimTargetPacket(
									stand.getId(), target, TrAimTargetPacket.PacketType.GENERIC_AIM_TARGET));
						}
					}
				}
			};
		}
		
	}
	
	@Override
	public Type<? extends CustomPacketPayload> type() {
		return type;
	}
	
}
