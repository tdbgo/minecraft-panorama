package kr.playcity.panorama.ui;

import kr.playcity.panorama.capture.PanoramaCaptureManager;
import kr.playcity.panorama.input.PanoramaKeybindings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class PanoramaCaptureOverlayScreen extends Screen {
	private final PanoramaCaptureManager manager;

	public PanoramaCaptureOverlayScreen(PanoramaCaptureManager manager) {
		super(Component.empty());
		this.manager = manager;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent key) {
		if (this.manager.isCapturing()
			&& PanoramaKeybindings.isControlDown(this.minecraft)
			&& PanoramaKeybindings.CANCEL.matches(key)) {
			this.manager.requestCancel();
			return true;
		}
		return super.keyPressed(key);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);

		int x = 8;
		int y = 8;

		Component line1 = this.manager.overlayLine1();
		Component line2 = this.manager.overlayLine2();

		if (line1 != null) {
			context.text(this.font, line1, x, y, 0xFFFFFF);
			y += 12;
		}
		if (line2 != null) {
			context.text(this.font, line2, x, y, 0xFFFFFF);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		// Keep the world visible while capturing; no blur.
	}
}
