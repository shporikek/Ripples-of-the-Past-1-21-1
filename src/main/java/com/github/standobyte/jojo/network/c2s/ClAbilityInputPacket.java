package com.github.standobyte.jojo.network.c2s;

import javax.annotation.Nullable;

import com.github.standobyte.jojo.PacketsRegister;
import com.github.standobyte.jojo.powersystem.Power;
import com.github.standobyte.jojo.powersystem.ability.Ability;
import com.github.standobyte.jojo.powersystem.ability.AbilityId.AbilityInputNetwork;
import com.github.standobyte.jojo.powersystem.ability.condition.AvailableAbilities;
import com.github.standobyte.jojo.powersystem.ability.condition.AvailableAbilities.AbilityConditionCheck;
import com.github.standobyte.jojo.powersystem.ability.input.AbilityInput;
import com.github.standobyte.jojo.powersystem.ability.input.AbilityInput.InputEventType;
import com.github.standobyte.jojo.powersystem.ability.input.ActionInputBuffer.BufferingState;
import com.github.standobyte.jojo.subsystems.target.ActionTarget;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class ClAbilityInputPacket implements CustomPacketPayload {
	private final short key;
	private final InputEventType inputEvent;
	
	private final Ability abilityEncode;
	private final AbilityInputNetwork abilityDecoded;
	private final ActionTarget aimTargetOnClick;
	private final byte[] extraInput;
	private final float timeTookToResolve;

	private final LivingEntity clUser;
	
	public static ClAbilityInputPacket keyPress(short key, LivingEntity user, 
			Ability baseAbility, InputEventType inputEvent, 
			ActionTarget aimTargetOnClick, byte[] extraInput, float timeTookToResolve) {
		return new ClAbilityInputPacket(key, inputEvent, user, baseAbility, null, aimTargetOnClick, extraInput, timeTookToResolve);
	}
	
	public static ClAbilityInputPacket releaseHold(short key) {
		return new ClAbilityInputPacket(key, InputEventType.RELEASE, null, null, null, null, null, 0);
	}
	
	private ClAbilityInputPacket(short key, InputEventType inputEvent, LivingEntity user, 
			@Nullable Ability abilityEncode, @Nullable AbilityInputNetwork abilityDecoded, 
			ActionTarget aimTargetOnClick, byte[] extraInput, float timeTookToResolve) {
		this.key = key;
		this.inputEvent = inputEvent;
		this.clUser = user;
		this.abilityEncode = abilityEncode;
		this.abilityDecoded = abilityDecoded;
		this.aimTargetOnClick = aimTargetOnClick;
		this.extraInput = extraInput;
		this.timeTookToResolve = timeTookToResolve;
	}

	
	
	private static CustomPacketPayload.Type<ClAbilityInputPacket> type;
	
	public static class Handler implements PacketsRegister.PacketOGHandler<ClAbilityInputPacket> {
		
		public Handler(ResourceLocation packetId) { 
			type = new CustomPacketPayload.Type<>(packetId);
		}

		@Override
		public Type<ClAbilityInputPacket> type() {
			return type;
		}

		@Override
		public void encode(ClAbilityInputPacket packet, RegistryFriendlyByteBuf buf) {
			buf.writeShort(packet.key);
			buf.writeEnum(packet.inputEvent);
			switch (packet.inputEvent) {
				case PRESS_CLICK, PRESS_HOLD -> {
					AbilityInputNetwork.encodeInput(buf, packet.clUser, packet.abilityEncode);
					ActionTarget.STREAM_CODEC_UNRESOLVED_ENTITY_ID.encode(buf, packet.aimTargetOnClick);
					buf.writeByteArray(packet.extraInput);
					buf.writeFloat(packet.timeTookToResolve);
				}
				case RELEASE -> {}
			}
		}

		@Override
		public ClAbilityInputPacket decode(RegistryFriendlyByteBuf buf) {
			short key = buf.readShort();
			InputEventType inputEvent = buf.readEnum(InputEventType.class);
			return switch (inputEvent) {
				case PRESS_CLICK, PRESS_HOLD -> {
					AbilityInputNetwork ability = AbilityInputNetwork.decodeInput(buf);
					ActionTarget aimTarget = ActionTarget.STREAM_CODEC_UNRESOLVED_ENTITY_ID.decode(buf);
					byte[] extraInput = buf.readByteArray();
					float timeTookToResolve = buf.readFloat();
					
					ClAbilityInputPacket packet = new ClAbilityInputPacket(key, inputEvent, null, 
							null, ability, 
							aimTarget, extraInput, timeTookToResolve);
					yield packet;
				}
				case RELEASE -> ClAbilityInputPacket.releaseHold(key);
			};
		}

		private FriendlyByteBuf extraInputBuf = new FriendlyByteBuf(Unpooled.buffer());
		@Override
		public void handle(ClAbilityInputPacket payload, IPayloadContext context) {
			Player player = context.player();
			switch (payload.inputEvent) {
				case PRESS_CLICK, PRESS_HOLD -> {
					Ability baseAbility = payload.abilityDecoded != null ? payload.abilityDecoded.getAbility(player, null) : null;
					if (baseAbility != null) {
						Power<?> power = baseAbility.getUserPower(player);
						if (power != null) {
							ActionTarget aimTarget = payload.aimTargetOnClick.resolveEntityId(player.level());
							AvailableAbilities abilities = power.getAvailableMovesHandler();
							AbilityConditionCheck abilityContainer = abilities.serverSideAbilityCheck(
									power, baseAbility.name(), aimTarget);
							if (AbilityInput.withConditionCheck(abilityContainer, player)) {
								extraInputBuf.writeBytes(payload.extraInput);
								AbilityInput.keyPress(payload.key, abilityContainer.ability,
										player, abilityContainer.aimTarget, extraInputBuf, 
										payload.inputEvent.inputMethod, payload.timeTookToResolve, 
										BufferingState.clickCanBuffer(), baseAbility.abilityId);
								extraInputBuf.clear();
							}
						}
					}
				}
				case RELEASE -> {
					AbilityInput.keyRelease(payload.key, player);
				}
			}
		}
		
	}
	
	@Override
	public Type<? extends CustomPacketPayload> type() {
		return type;
	}
	
}
