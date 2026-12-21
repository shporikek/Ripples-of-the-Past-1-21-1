package com.github.standobyte.jojo.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.github.standobyte.jojo.mixininterface.PlayerTechnicalAttachments;
import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInputState;
import com.github.standobyte.jojo.subsystems.target.ActionTargetAim;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

@Mixin(LivingEntity.class)
public abstract class LivingEntityAttachments extends Entity implements PlayerTechnicalAttachments {
	@Unique private EntityActionInputState inputStuff;
	@Unique private ActionTargetAim aimTarget;

	public LivingEntityAttachments(EntityType<?> entityType, Level level) {
		super(entityType, level);
	}

	@Override
	public EntityActionInputState jojo_ripples$inputHeldKeysAndBuffering() {
		if (inputStuff == null) {
			inputStuff = new EntityActionInputState(((LivingEntity) (Entity) this));
		}
		return inputStuff;
	}

	@Override
	public ActionTargetAim jojo_ripples$aimTargetFromClient() {
		if (aimTarget == null) {
			aimTarget = new ActionTargetAim();
		}
		return aimTarget;
	}

}
