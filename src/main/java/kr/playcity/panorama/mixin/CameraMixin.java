package kr.playcity.panorama.mixin;

import kr.playcity.panorama.PanoramaCaptureClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	protected abstract void setPosition(Vec3 pos);

	@Inject(
		method = "update(Lnet/minecraft/client/DeltaTracker;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V",
			shift = At.Shift.AFTER
		),
		require = 1,
		expect = 1
	)
	private void panorama$lockVirtualCameraPosition(
		DeltaTracker deltaTracker,
		CallbackInfo ci
	) {
		if (!PanoramaCaptureClient.CAPTURE.shouldLockVirtualCameraPosition()) {
			return;
		}

		setPosition(new Vec3(
			PanoramaCaptureClient.CAPTURE.virtualCameraX(),
			PanoramaCaptureClient.CAPTURE.virtualCameraY(),
			PanoramaCaptureClient.CAPTURE.virtualCameraZ()
		));
	}
}
