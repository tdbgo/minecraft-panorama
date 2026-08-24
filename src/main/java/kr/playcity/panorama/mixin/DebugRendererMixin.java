package kr.playcity.panorama.mixin;

import kr.playcity.panorama.route.PanoramaRouteMarkerRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
	@Inject(method = "emitGizmos", at = @At("TAIL"), require = 1, expect = 1)
	private void panorama$renderRouteMarkers(
		Frustum frustum,
		double cameraX,
		double cameraY,
		double cameraZ,
		float tickProgress,
		CallbackInfo ci
	) {
		PanoramaRouteMarkerRenderer.renderLate(cameraX, cameraY, cameraZ);
	}
}
