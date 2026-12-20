package com.github.standobyte.jojo.powersystem.ability.input;

import javax.annotation.Nullable;

import com.github.standobyte.jojo.powersystem.Power;
import com.github.standobyte.jojo.powersystem.ability.Ability;
import com.github.standobyte.jojo.powersystem.ability.AbilityId;
import com.github.standobyte.jojo.powersystem.ability.condition.AvailableAbilities;
import com.github.standobyte.jojo.powersystem.ability.condition.AvailableAbilities.AbilityConditionCheck;
import com.github.standobyte.jojo.powersystem.ability.controls.InputMethod;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInputState;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInputState.HeldInputEntry;
import com.github.standobyte.jojo.powersystem.entityaction.HeldInput;
import com.github.standobyte.jojo.subsystems.target.ActionTarget;
import com.github.standobyte.jojo.util.functions_network.NetworkUtil;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.LivingEntity;

public class ActionInputBuffer {
	protected BufferedInputEntry buffered;

	public void bufferClickInput(AbilityId abilityToBuffer, ActionTarget aimTarget, ByteBuf extraInput) {
		this.buffered = new BufferedInputEntry(abilityToBuffer, InputMethod.CLICK, aimTarget, NetworkUtil.copyArrayFromBuf(extraInput));
	}

	public HeldInput bufferHeldInput(AbilityId abilityToBuffer, ActionTarget aimTarget, ByteBuf extraInput) {
		this.buffered = new BufferedInputEntry(abilityToBuffer, InputMethod.HOLD, aimTarget, NetworkUtil.copyArrayFromBuf(extraInput));
		return buffered;
	}
	
	public static class BufferingState {
		protected boolean canBuffer;
		protected boolean isAlreadyBuffered;
		public boolean shouldBuffer;
		public boolean isActionSuccess;
		
		public static BufferingState clickCanBuffer() {
			BufferingState obj = new BufferingState();
			obj.canBuffer = true;
			return obj;
		}
		
		protected static final BufferingState CLICK_ONLY = new BufferingState();
		public static BufferingState clickOnly() {
			return CLICK_ONLY;
		}
		
		public static BufferingState buffered() {
			BufferingState obj = new BufferingState();
			obj.isAlreadyBuffered = true;
			return obj;
		}
		
		public boolean canBuffer() {
			return canBuffer;
		}
		
		public boolean isBuffered() {
			return isAlreadyBuffered;
		}
		
		public void setToBuffer() {
			this.shouldBuffer = true;
		}
		
		public void setActionSuccess() {
			this.isActionSuccess = true;
		}
	}

	private FriendlyByteBuf inputBuf = new FriendlyByteBuf(Unpooled.buffer());
	public void tickInputBuffer(EntityActionInputState userInput) {
		LivingEntity user = userInput.user;
		if (user.level().isClientSide()) return;

		if (buffered != null) {
			AbilityId baseAbilityId = buffered.baseAbilityId;
			Power<?> power = baseAbilityId.powerClass().get(user);
			if (power != null && power.hasPower() && baseAbilityId.powerTypeId().equals(power.getPowerType().getId())) {
				AvailableAbilities abilities = power.getAvailableMovesHandler();
				AbilityConditionCheck abilityContainer = abilities.serverSideAbilityCheck(
						power, baseAbilityId.nameInMoveset(), buffered.aimTarget);
				if (abilityContainer != null && abilityContainer.conditionCheck.positive()) {
					Ability ability = abilityContainer.ability;
					BufferingState bufferingState = BufferingState.buffered();
					byte[] extraInput = buffered.extraInput;
					if (extraInput != null) {
						inputBuf.writeBytes(extraInput);
					}
					HeldInput newAction = ability.onKeyPress(user.level(), user, abilityContainer.aimTarget, inputBuf, 
							buffered.inputMethod, 0, bufferingState);
					inputBuf.clear();
					if (bufferingState.isActionSuccess) {
						for (HeldInputEntry heldKeyAction : userInput.heldKeys.values()) {
							if (heldKeyAction.action == buffered) {
								// Update the held key callback, to be able to stop the new action when the key is released by the player
								heldKeyAction.action = newAction;
								heldKeyAction.syncToPlayerPowerUser(user);
								break;
							}
						}
						buffered = null;
					}
				}
			}
			else {
				buffered = null;
			}
		}
	}
	
	public static ActionInputBuffer get(LivingEntity user) {
		EntityActionInputState inputState = EntityActionInputState.get(user);
		return inputState != null ? inputState.inputBuffer : null;
	}


	public static record BufferedInputEntry(AbilityId baseAbilityId, InputMethod inputMethod, 
			ActionTarget aimTarget, @Nullable byte[] extraInput) implements HeldInput {

		@Override
		public void onKeyRelease(LivingEntity user) {
			ActionInputBuffer inputBuffer = ActionInputBuffer.get(user);
			if (inputBuffer == null) return;
			
			// Remove itself from the input buffer, if the key was released before the queued action could start

			if (inputMethod == InputMethod.HOLD) {
				EntityActionInputState inputState = EntityActionInputState.get(user);
				if (inputState != null) {
					if (inputState.inputBuffer.buffered == this) {
						inputState.inputBuffer.buffered = null;
					}
				}
			}
		}

	}
}
