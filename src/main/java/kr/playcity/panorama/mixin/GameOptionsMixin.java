package kr.playcity.panorama.mixin;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.input.PanoramaKeybindings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

@Mixin(Options.class)
public abstract class GameOptionsMixin {
	@Shadow
	@Final
	@Mutable
	public KeyMapping[] keyMappings;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void panorama$addModKeybindings(Minecraft client, File optionsFile, CallbackInfo ci) {
		try {
			PanoramaKeybindings.initIfNeeded();
			this.keyMappings = appendIfMissing(this.keyMappings, PanoramaKeybindings.CAPTURE, PanoramaKeybindings.OPEN_CONFIG, PanoramaKeybindings.CANCEL);
		} catch (Throwable t) {
			PanoramaCaptureClient.LOGGER.error("Failed to register keybindings", t);
		}
	}

	private static KeyMapping[] appendIfMissing(KeyMapping[] original, KeyMapping... toAdd) {
		int missing = 0;
		for (KeyMapping binding : toAdd) {
			if (binding == null) {
				continue;
			}
			if (!contains(original, binding)) {
				missing++;
			}
		}
		if (missing == 0) {
			return original;
		}

		KeyMapping[] out = new KeyMapping[original.length + missing];
		System.arraycopy(original, 0, out, 0, original.length);

		int idx = original.length;
		for (KeyMapping binding : toAdd) {
			if (binding == null) {
				continue;
			}
			if (!contains(original, binding)) {
				out[idx++] = binding;
			}
		}
		return out;
	}

	private static boolean contains(KeyMapping[] keys, KeyMapping needle) {
		for (KeyMapping key : keys) {
			if (key == needle) {
				return true;
			}
		}
		return false;
	}
}
