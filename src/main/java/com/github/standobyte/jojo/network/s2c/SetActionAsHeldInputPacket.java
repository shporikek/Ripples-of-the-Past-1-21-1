package com.github.standobyte.jojo.network.s2c;

import com.github.standobyte.jojo.PacketsRegister;
import com.github.standobyte.jojo.client.ClientProxy;
import com.github.standobyte.jojo.init.ModDataAttachmentTypes;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInputState;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInputState.HeldInputEntry;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInstance;
import com.github.standobyte.jojo.powersystem.entityaction.LivingComponentAction;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SetActionAsHeldInputPacket(short keyId, int playerId, int actionPerformerId, int actionId) implements CustomPacketPayload {
	
	private static CustomPacketPayload.Type<SetActionAsHeldInputPacket> type;
	
	public static class Handler implements PacketsRegister.PacketCodecHandler<SetActionAsHeldInputPacket> {
		
		public Handler(ResourceLocation packetId) { 
			type = new CustomPacketPayload.Type<>(packetId);
		}

		@Override
		public Type<SetActionAsHeldInputPacket> type() {
			return type;
		}

		@Override
		public StreamCodec<? super RegistryFriendlyByteBuf, SetActionAsHeldInputPacket> reader() {
			return STREAM_CODEC;
		}
		
		
		public static final StreamCodec<RegistryFriendlyByteBuf, SetActionAsHeldInputPacket> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.SHORT, SetActionAsHeldInputPacket::keyId,
				ByteBufCodecs.VAR_INT, SetActionAsHeldInputPacket::playerId,
				ByteBufCodecs.INT, SetActionAsHeldInputPacket::actionPerformerId,
				ByteBufCodecs.VAR_INT, SetActionAsHeldInputPacket::actionId,
				SetActionAsHeldInputPacket::new);

		@Override
		public void handle(SetActionAsHeldInputPacket payload, IPayloadContext context) {
			LivingEntity player = ClientProxy.getClientPlayer();
			if (player != null && player.getId() == payload.playerId) {
				LivingEntity performer = payload.actionPerformerId == payload.playerId ? player : 
					ClientProxy.getEntityById(payload.actionPerformerId) instanceof LivingEntity living ? living : null;
				if (performer != null) {
					EntityActionInstance action = LivingComponentAction.getCurEntityAction(performer);
					if (action != null && action.id == payload.actionId) {
						EntityActionInputState inputHandler = player.getData(ModDataAttachmentTypes.ENTITY_ABILITY_INPUT.get());
						if (inputHandler != null) {
							short keyId = payload.keyId;
							HeldInputEntry heldInput = new HeldInputEntry(keyId, action);
							inputHandler.heldKeys.put(keyId, heldInput);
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
