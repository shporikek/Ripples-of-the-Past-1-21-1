package com.github.standobyte.jojoimpl.stands.theworld.timestop.client;

import org.lwjgl.opengl.GL30;

import com.github.standobyte.jojo.core.JojoMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = JojoMod.MOD_ID, value = Dist.CLIENT)
public class TimeStopFrozenFrame {
	private static TextureTarget frozenTarget;
	private static boolean captured;

	public static boolean isBlinded() {
		return TimeStopClientState.isTimeStopped
				&& TimeStopClientState.isCameraEntityFrozen
				&& !TimeStopClientState.canSeeInStoppedTime;
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onRenderLevelStage(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;

		if (isBlinded()) {
			if (!captured) {
				capture(Minecraft.getInstance());
				captured = true;
			}
		} else {
			captured = false;
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onRenderGuiPost(RenderGuiEvent.Post event) {
		if (!captured || frozenTarget == null || !isBlinded()) return;

		float width = event.getGuiGraphics().guiWidth() + 2.0F;
		float height = event.getGuiGraphics().guiHeight() + 2.0F;

		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.disableBlend();

		RenderSystem.setShader(GameRenderer::getPositionTexShader);
		RenderSystem.setShaderTexture(0, frozenTarget.getColorTextureId());
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		buffer.addVertex(-1.0F, height, 0.0F).setUv(0.0F, 0.0F);
		buffer.addVertex(width, height, 0.0F).setUv(1.0F, 0.0F);
		buffer.addVertex(width, -1.0F, 0.0F).setUv(1.0F, 1.0F);
		buffer.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 1.0F);
		BufferUploader.drawWithShader(buffer.buildOrThrow());

		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
	}

	private static void capture(Minecraft mc) {
		RenderTarget mainTarget = mc.getMainRenderTarget();
		int width = mainTarget.width;
		int height = mainTarget.height;

		if (frozenTarget == null) {
			frozenTarget = new TextureTarget(width, height, false, Minecraft.ON_OSX);
		} else if (frozenTarget.width != width || frozenTarget.height != height) {
			frozenTarget.resize(width, height, Minecraft.ON_OSX);
		}

		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainTarget.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frozenTarget.frameBufferId);
		GL30.glBlitFramebuffer(
				0, 0, width, height,
				0, 0, width, height,
				GL30.GL_COLOR_BUFFER_BIT,
				GL30.GL_NEAREST);
		mainTarget.bindWrite(true);
	}
}
