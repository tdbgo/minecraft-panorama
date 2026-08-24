package kr.playcity.panorama;

import kr.playcity.panorama.capture.PanoramaCaptureManager;
import kr.playcity.panorama.config.PanoramaConfigManager;
import kr.playcity.panorama.input.PanoramaKeybindings;
import kr.playcity.panorama.route.PanoramaRouteController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ClientModInitializer;

public final class PanoramaCaptureClient implements ClientModInitializer {
	public static final String MOD_ID = "panorama_capture";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final PanoramaConfigManager CONFIG = new PanoramaConfigManager();
	public static final PanoramaCaptureManager CAPTURE = new PanoramaCaptureManager();
	public static final PanoramaRouteController ROUTE = new PanoramaRouteController();

	@Override
	public void onInitializeClient() {
		try {
			CONFIG.load();
			ROUTE.applyConfig(CONFIG.get());
		} catch (Throwable t) {
			LOGGER.error("Failed to load config", t);
		}

		try {
			PanoramaKeybindings.initIfNeeded();
		} catch (Throwable t) {
			LOGGER.error("Failed to initialize keybindings", t);
		}
	}
}
