package com.github.standobyte.jojo.client.input;

import javax.annotation.Nullable;

import org.jetbrains.annotations.ApiStatus;

import com.github.standobyte.jojo.client.ClientGlobals;
import com.github.standobyte.jojo.client.util.functions.ClientUtil;
import com.github.standobyte.jojo.network.c2s.ClAimTargetPacket;
import com.github.standobyte.jojo.powersystem.ability.Ability;
import com.github.standobyte.jojo.powersystem.standpower.entity.StandEntity;
import com.github.standobyte.jojo.subsystems.target.ActionTarget;
import com.github.standobyte.jojo.subsystems.target.ActionTarget.TargetType;
import com.github.standobyte.jojo.subsystems.target.ActionTargetAim;
import com.github.standobyte.jojo.subsystems.target.AimOptions;
import com.github.standobyte.jojo.subsystems.target.AimOptions.EntityPickContext;
import com.github.standobyte.jojo.subsystems.target.AimOptions.TryGetEntityWithStandIfEmpty;
import com.github.standobyte.jojo.subsystems.target.AimOptions.UseStandPrecision;
import com.github.standobyte.jojo.subsystems.target.HitResultUtil;
import com.github.standobyte.jojo.util.functions.AttributeUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

public class ClientsideAim {
	
	@Nullable
	public static LivingEntity getCameraLivingEntity(Minecraft mc) {
		Entity cameraEntity = mc.getCameraEntity();
		if (cameraEntity != null  && cameraEntity == mc.player || cameraEntity == null) {
			return mc.player;
		}
		if (cameraEntity instanceof LivingEntity livingCameraEntity) {
			return livingCameraEntity;
		}
		return null;
	}
	
	protected static final AimOptions.EnumPermutations OPTION_PERMUTATIONS = new AimOptions.EnumPermutations(
			EntityPickContext.values(), 
			ClipContext.Block.values(), 
			ClipContext.Fluid.values(), 
			UseStandPrecision.values(), 
			TryGetEntityWithStandIfEmpty.values());
	protected static final int CACHE_SIZE = OPTION_PERMUTATIONS.count + 1;
	protected static ActionTarget[] cache = new ActionTarget[CACHE_SIZE];
	protected static float partialTick;
	
	public static ActionTarget getVanillaTarget() {
		int cacheIndex = CACHE_SIZE - 1;
		ActionTarget target = cache[cacheIndex];
		if (target == null) {
			Minecraft mc = Minecraft.getInstance();
			target = mc.hitResult != null ? ActionTarget.fromVanilla(mc.hitResult) : ActionTarget.EMPTY;
			cache[cacheIndex] = target;
		}
		return target;
	}

	/**
	 * Is used in overrides of {@link Ability#cl_aim()}, which retrieves aim target for each specific ability
	 * (which is then sent to server, or can also be used to replace it with a variation, or change name/icon).
	 * You don't have to use this particular method, and can just use {@link HitResultUtil} directly, or make any aiming function you want,
	 * it's just that this one caches the result for this specific tick, 
	 * so that multiple abilities that use the same arguments don't do the same aim calculations multiple times for the same result.
	 */
	public static ActionTarget getAim(
			EntityPickContext entityPick, 
			ClipContext.Block blockPick, 
			ClipContext.Fluid fluidPick, 
			UseStandPrecision useStandPrecision,
			TryGetEntityWithStandIfEmpty tryGetEntityWithStandIfEmpty) {
		int cacheIndex = OPTION_PERMUTATIONS.getIndex(
				entityPick,
				blockPick,
				fluidPick,
				useStandPrecision,
				tryGetEntityWithStandIfEmpty);
		ActionTarget target = cache[cacheIndex];
		if (target == null) {
			target = doAim(entityPick, blockPick, fluidPick, useStandPrecision, tryGetEntityWithStandIfEmpty);
			cache[cacheIndex] = target;
		}
		return target;
	}
	
	protected static ActionTarget doAim(
			EntityPickContext entityPick, 
			ClipContext.Block blockPick, 
			ClipContext.Fluid fluidPick, 
			UseStandPrecision useStandPrecision,
			TryGetEntityWithStandIfEmpty tryGetEntityWithStandIfEmpty) {
		Minecraft mc = Minecraft.getInstance();
		LivingEntity player = mc.player;
		if (mc.level == null || player == null) {
			return ActionTarget.EMPTY;
		}
		
		Entity cameraEntity = ClientUtil.getCameraEntity();
		Vec3 lookPos = cameraEntity.getEyePosition(partialTick);
		Vec3 lookVec = cameraEntity.calculateViewVector(
				Mth.clamp(partialTick, cameraEntity.xRotO, cameraEntity.getXRot()), 
				Mth.clamp(partialTick, cameraEntity.yRotO, cameraEntity.getYRot()));
		double blockMaxRange = AttributeUtil.ifLivingGetValueOrDefault(cameraEntity, Attributes.BLOCK_INTERACTION_RANGE);
		double entityMaxRange = AttributeUtil.ifLivingGetValueOrDefault(cameraEntity, Attributes.ENTITY_INTERACTION_RANGE);
		if (precisionAimingDisabled(mc)) {
			useStandPrecision = UseStandPrecision.FALSE;
		}
		double standPrecision = useStandPrecision != UseStandPrecision.FALSE && ClientGlobals.playerStandEntity != null ? ClientGlobals.playerStandEntity.getPrecision() : 0;
		ActionTarget target = HitResultUtil.clip(lookPos, lookVec, 
				blockMaxRange, entityMaxRange, 
				mc.level, entity -> entityPick.canAimAt(player, entity), 
				blockPick, fluidPick, 
				cameraEntity, 
				standPrecision, useStandPrecision == UseStandPrecision.TRUE);
		
		boolean retryAsStand = tryGetEntityWithStandIfEmpty == TryGetEntityWithStandIfEmpty.TRUE && (
				target.getType() == TargetType.EMPTY
				|| target.getType() != TargetType.ENTITY && useStandPrecision == UseStandPrecision.TRUE);
		if (retryAsStand) {
			Entity standEntity = ClientGlobals.playerStandEntity;
			if (standEntity != null) {
				Vec3 standLookPos = standEntity.getEyePosition(partialTick);
				Vec3 standLookVec = standEntity.calculateViewVector(
						Mth.clamp(partialTick, standEntity.xRotO, standEntity.getXRot()), 
						Mth.clamp(partialTick, standEntity.yRotO, standEntity.getYRot()));
				double standBlockMaxRange = AttributeUtil.ifLivingGetValueOrDefault(standEntity, Attributes.BLOCK_INTERACTION_RANGE);
				double standEntityMaxRange = AttributeUtil.ifLivingGetValueOrDefault(standEntity, Attributes.ENTITY_INTERACTION_RANGE);
				ActionTarget standTarget = HitResultUtil.clip(standLookPos, standLookVec, 
						standBlockMaxRange, standEntityMaxRange, 
						mc.level, entity -> entityPick.canAimAt(player, entity), 
						blockPick, fluidPick, 
						standEntity, 
						standPrecision, useStandPrecision == UseStandPrecision.TRUE);
				if (standTarget.getType() == TargetType.ENTITY) {
					target = standTarget;
				}
			}
		}
		
		return target;
	}
	
	public static boolean precisionAimingDisabled(Minecraft mc) {
		return mc.player == null || mc.player.isShiftKeyDown();
	}
	
	
	public static ActionTarget cameraEntityAimTarget = ActionTarget.EMPTY;
	@Nullable public static ActionTargetAim playerAim;
	@Nullable public static ActionTargetAim standAim;
	@ApiStatus.Internal
	public static void updateTarget(Minecraft mc, float partialTick) {
		cameraEntityAimTarget = ActionTarget.EMPTY;
		for (int i = 0; i < cache.length; i++) {
			cache[i] = null;
		}
		ClientsideAim.partialTick = partialTick;
		
		StandEntity stand = ClientGlobals.playerStandEntity;
		
		if (mc.player != null) {
			playerAim = ActionTargetAim.getTargetFromClient(mc.player);
			playerAim.setTarget(ActionTarget.EMPTY);
		}
		else {
			playerAim = null;
		}
		
		if (stand != null) {
			standAim = ActionTargetAim.getTargetFromClient(stand);
			standAim.setTarget(ActionTarget.EMPTY);
		}
		else {
			standAim = null;
		}
		
		if (mc.level == null || mc.player == null) {
			return;
		}
		
		Entity cameraEntity = ClientUtil.getCameraEntity();
		boolean redoAim = true;
		if (mc.hitResult != null) {
			ActionTarget vanillaAimTarget = ActionTarget.fromVanilla(mc.hitResult);
			boolean useVanillaTarget = switch (vanillaAimTarget.getType()) {
				case BLOCK -> {
					BlockPos blockPos = vanillaAimTarget.getBlockPos();
					BlockState blockState = mc.level.getBlockState(blockPos);
					VoxelShape collisionShape = blockState.getCollisionShape(mc.level, blockPos);
					yield !collisionShape.isEmpty();
				}
				case ENTITY -> EntityPickContext.ANY_EXCEPT_PLAYER.canAimAt(mc.player, vanillaAimTarget.getEntity());
				default -> true;
			};
			if (useVanillaTarget) {
				redoAim = false;
				cameraEntityAimTarget = vanillaAimTarget;
			}
		}
		if (redoAim) {
			cameraEntityAimTarget = getAim(
					EntityPickContext.ANY_EXCEPT_PLAYER, 
					ClipContext.Block.COLLIDER, 
					ClipContext.Fluid.NONE, 
					UseStandPrecision.FALSE,
					TryGetEntityWithStandIfEmpty.FALSE);
		}

		if (playerAim != null) {
			boolean isPlayerCameraEntity = cameraEntity == mc.player;
			if (isPlayerCameraEntity) {
				playerAim.setTarget(cameraEntityAimTarget);
			}
			else {
				playerAim.setTarget(ActionTarget.EMPTY);
			}
		}
		
		if (stand != null && standAim != null) {
			ActionTarget standIdleTarget = getAim(
					EntityPickContext.PLAYER_CAN_HIT, 
					ClipContext.Block.COLLIDER, 
					ClipContext.Fluid.NONE, 
					UseStandPrecision.IF_NOT_HOVERING_BLOCK_TARGET,
					TryGetEntityWithStandIfEmpty.FALSE);
			standAim.setTarget(standIdleTarget);
		}
	}
	
	@ApiStatus.Internal
	public static void updateTargetWithServer(Minecraft mc) {
		if (mc.level != null) {
			if (playerAim != null && playerAim.checkDirty()) {
				PacketDistributor.sendToServer(new ClAimTargetPacket(playerAim.getTarget(), ClAimTargetPacket.PacketType.PLAYER_AIM_TARGET));
			}
			
			if (standAim != null && standAim.checkDirty()) {
				PacketDistributor.sendToServer(new ClAimTargetPacket(standAim.getTarget(), ClAimTargetPacket.PacketType.STAND_IDLE_AIM_TARGET));
			}
		}
	}

}
