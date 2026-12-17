package com.github.standobyte.jojo.subsystems.target;

import com.github.standobyte.jojo.util.functions.FriendlyFireCheck;
import com.github.standobyte.v1_21_4_stuff.missingmethods._EntitySelector;

import net.minecraft.world.entity.Entity;

public class AimOptions {

	public enum EntityPickContext {
		ANY,
		ANY_EXCEPT_PLAYER,
		PLAYER_CAN_HIT;
		
		public boolean canAimAt(Entity player, Entity target) {
			if (target == null || !_EntitySelector.CAN_BE_PICKED.test(target) || target.isRemoved()) {
				return false;
			}
			return switch (this) {
				case ANY -> true;
				case ANY_EXCEPT_PLAYER -> target != player;
				case PLAYER_CAN_HIT -> target != player
						&& target.isAlive()
						&& !target.isPassengerOfSameVehicle(player)
						&& FriendlyFireCheck.isAllowedToHurt(player, target);
			};
		}
	}

	public enum UseStandPrecision {
		TRUE,
		FALSE,
		/** In case you want to target a block with a move that can target both entities and blocks (e.g. stand punches/grabs) */
		IF_NOT_HOVERING_BLOCK_TARGET
	}

	public enum TryGetEntityWithStandIfEmpty {
		/** Gives a bit more range */
		TRUE,
		FALSE
	}

	/* A util class for caching an array of different ActionTarget instances
	 * depending on the enum argument values of ClientsideAim.getAim()
	 */
	public static class EnumPermutations {
		private final int[] valuesLengths;
		public final int count;

		public EnumPermutations(Enum<?>[]... classes) {
			this.valuesLengths = new int[classes.length];
			int count = 1;
			int i = 0;
			for (Enum<?>[] enumValues : classes) {
				int length = enumValues.length;
				valuesLengths[i++] = length;
				count *= length;
			}
			this.count = count;
		}

		/** The arguments must be in the same order of enum classes as passed to the constructor. */
		public int getIndex(Enum<?>... values) {
			int index = 0;
			int i = 0;
			for (Enum<?> option : values) {
				int digitMult = 1;
				for (int j = i + 1; j < valuesLengths.length; j++) {
					digitMult *= valuesLengths[j];
				}
				index += option.ordinal() * digitMult;
				i++;
			}
			return index;
		}
	}
}
