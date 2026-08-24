package kr.playcity.panorama.util;

import java.nio.file.Path;

public final class PanoramaPaths {
	private PanoramaPaths() {
	}

	public static Path panoramasDir() {
		return FabricLoaderCompat.getGameDir().resolve("playcity_panos");
	}
}
