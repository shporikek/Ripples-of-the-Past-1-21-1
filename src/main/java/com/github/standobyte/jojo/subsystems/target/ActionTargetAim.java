package com.github.standobyte.jojo.subsystems.target;

import com.github.standobyte.jojo.mixininterface.PlayerTechnicalAttachments;

import net.minecraft.world.entity.LivingEntity;

/**
 * Aim target that is constantly synchronized from player client to server
 */
public class ActionTargetAim {
	protected ActionTarget target = ActionTarget.EMPTY;
	protected ActionTarget targetPrev = ActionTarget.EMPTY;
	
	public void setTarget(ActionTarget target) {
		this.target = target;
	}
	
	public boolean checkDirty() {
		boolean dirty = !target.equals(targetPrev);
		this.targetPrev = target;
		return dirty;
	}
	
	public ActionTarget getTarget() {
		return target;
	}
	
	public static ActionTargetAim getTargetFromClient(LivingEntity playerOrStand) {
		return ((PlayerTechnicalAttachments) playerOrStand).jojo_ripples$aimTargetFromClient();
	}
	
}
