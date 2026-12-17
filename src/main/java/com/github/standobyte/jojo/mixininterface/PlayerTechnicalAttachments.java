package com.github.standobyte.jojo.mixininterface;

import com.github.standobyte.jojo.powersystem.entityaction.EntityActionInputState;
import com.github.standobyte.jojo.subsystems.target.ActionTargetAim;

public interface PlayerTechnicalAttachments {
	EntityActionInputState jojo_ripples$inputHeldKeysAndBuffering();
	ActionTargetAim jojo_ripples$aimTargetFromClient();
}
