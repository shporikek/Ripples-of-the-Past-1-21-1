package com.github.standobyte.jojo.network.s2c;

import com.github.standobyte.jojo.PacketsRegister;
import com.github.standobyte.jojo.client.ClientProxy;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInstance;
import com.github.standobyte.jojo.powersystem.entityaction.LivingComponentAction;
import com.github.standobyte.jojo.subsystems.target.ActionTarget;
import com.github.standobyte.jojo.subsystems.target.ActionTargetAim;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class TrAimTargetPacket implements CustomPacketPayload {
	private final int entityId;
	private final ActionTarget target;
	private final PacketType packetType;
	private final int actionId;
	
	public TrAimTargetPacket(int entityId, ActionTarget target, PacketType packetType) {
		this(entityId, target, packetType, 0);
	}
	
	public TrAimTargetPacket(int entityId, ActionTarget target, PacketType packetType, int actionId) {
		this.entityId = entityId;
		this.target = target;
		this.packetType = packetType;
		this.actionId = actionId;
	}
	
	public enum PacketType {
		GENERIC_AIM_TARGET,
		ACTION_AIM_TARGET,
		ACTION_STAND_ROTATION_TARGET
	}

	
	
	private static CustomPacketPayload.Type<TrAimTargetPacket> type;
	
	public static class Handler implements PacketsRegister.PacketOGHandler<TrAimTargetPacket> {
		
		public Handler(ResourceLocation packetId) { 
			type = new CustomPacketPayload.Type<>(packetId);
		}

		@Override
		public Type<TrAimTargetPacket> type() {
			return type;
		}

		@Override
		public void encode(TrAimTargetPacket packet, RegistryFriendlyByteBuf buf) {
			buf.writeInt(packet.entityId);
			ActionTarget.STREAM_CODEC_UNRESOLVED_ENTITY_ID.encode(buf, packet.target);
			buf.writeEnum(packet.packetType);
			buf.writeVarInt(packet.actionId);
		}

		@Override
		public TrAimTargetPacket decode(RegistryFriendlyByteBuf buf) {
			return new TrAimTargetPacket(
					buf.readInt(), 
					ActionTarget.STREAM_CODEC_UNRESOLVED_ENTITY_ID.decode(buf),
					buf.readEnum(PacketType.class),
					buf.readVarInt());
		}

		@Override
		public void handle(TrAimTargetPacket payload, IPayloadContext context) {
			Entity entity = ClientProxy.getEntityById(payload.entityId);
			if (entity instanceof LivingEntity living) {
				ActionTarget target = payload.target.resolveEntityId(entity.level());
				switch (payload.packetType) {
					case GENERIC_AIM_TARGET -> {
						ActionTargetAim targetContainer = ActionTargetAim.getTargetFromClient(living);
						if (targetContainer != null) {
							targetContainer.setTarget(target);
						}
					}
					case ACTION_AIM_TARGET -> {
						EntityActionInstance action = LivingComponentAction.getCurEntityAction(living);
						if (action != null && action.id == payload.actionId) {
							action.clientAimTarget = target;
						}
					}
					case ACTION_STAND_ROTATION_TARGET -> {
						EntityActionInstance action = LivingComponentAction.getCurEntityAction(living);
						if (action != null && action.id == payload.actionId) {
							action.standRotationTarget = target;
						}
					}
				}
			}
		}
		
	}
	
	@Override
	public Type<? extends CustomPacketPayload> type() {
		return type;
	}
	
}
