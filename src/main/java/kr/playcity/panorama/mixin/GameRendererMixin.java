package kr.playcity.panorama.mixin;

import kr.playcity.panorama.PanoramaCaptureClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	private static boolean panorama$renderHookFailureLogged;

	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void panorama$afterRenderWorld(DeltaTracker tickCounter, CallbackInfo ci) {
		// Capture right after world rendering, before UI overlays render.
		try {
			PanoramaCaptureClient.CAPTURE.onRenderWorldTail(Minecraft.getInstance());
		} catch (Throwable t) {
			if (!panorama$renderHookFailureLogged) {
				panorama$renderHookFailureLogged = true;
				PanoramaCaptureClient.LOGGER.error("Panorama render hook failed", t);
			}
		}
	}
}
