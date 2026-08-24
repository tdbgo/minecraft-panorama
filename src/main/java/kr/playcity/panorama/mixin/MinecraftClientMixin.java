package kr.playcity.panorama.mixin;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.input.PanoramaKeybindings;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void panorama$onTick(CallbackInfo ci) {
		Minecraft client = (Minecraft) (Object) this;
		PanoramaKeybindings.onClientTick(client);
		PanoramaCaptureClient.ROUTE.tick(client);
		PanoramaCaptureClient.CAPTURE.tick(client);
	}
}
