package kr.playcity.panorama.mixin;

import kr.playcity.panorama.ui.PanoramaConfigScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
	protected GameMenuScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void panorama$addPanoramaButton(CallbackInfo ci) {
		if (this.minecraft == null) {
			return;
		}

		int x = this.width / 2 - 102;
		int y = this.height / 4 + 144; // place below the disconnect button to avoid overlap

		this.addRenderableWidget(
			Button.builder(
					Component.translatable("text.panorama_capture.menu.title"),
					button -> this.minecraft.gui.setScreen(new PanoramaConfigScreen((Screen) (Object) this))
				)
				.bounds(x, y, 204, 20)
				.build()
		);
	}
}
