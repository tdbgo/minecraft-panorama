package kr.playcity.panorama.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PanoramaConfigTest {
	@Test
	void sanitized_ClampsRouteShaderSettleLevel() {
		PanoramaConfig config = new PanoramaConfig();
		config.routeShaderSettleLevel = 99;

		PanoramaConfig sanitized = config.sanitized();

		assertEquals(3, sanitized.routeShaderSettleLevel);
		assertEquals(1_000L, sanitized.routeShaderSettleMinMs());
		assertEquals(5, sanitized.routeShaderSettleWorldRenders());
	}

	@Test
	void routeShaderSettleLevel_OffDisablesGap() {
		PanoramaConfig config = new PanoramaConfig();
		config.routeShaderSettleLevel = 0;

		assertEquals(0L, config.routeShaderSettleMinMs());
		assertEquals(0, config.routeShaderSettleWorldRenders());
	}

	@Test
	void defaults_ProtectRouteCaptureQuality() {
		PanoramaConfig config = new PanoramaConfig();

		assertEquals(true, config.routeAutoTeleport);
		assertEquals(true, config.routeWaitForChunks);
		assertEquals(false, config.routeCameraOnly);
		assertEquals(true, config.routeCameraWarmup);
		assertEquals(8, config.routeChunkRadius);
	}

	@Test
	void sanitized_ClampsChunkCoverageRadius() {
		PanoramaConfig config = new PanoramaConfig();
		config.routeChunkRadius = 100;

		assertEquals(16, config.sanitized().routeChunkRadius);
	}
}
