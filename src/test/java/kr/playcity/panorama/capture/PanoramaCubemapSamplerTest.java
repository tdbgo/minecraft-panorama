package kr.playcity.panorama.capture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class PanoramaCubemapSamplerTest {
	@Test
	void faceSelection_CardinalAxes() {
		assertEquals(PanoramaCubemapFace.FRONT, PanoramaCubemapSampler.faceUv(0, 0, 1).face());
		assertEquals(PanoramaCubemapFace.BACK, PanoramaCubemapSampler.faceUv(0, 0, -1).face());
		assertEquals(PanoramaCubemapFace.RIGHT, PanoramaCubemapSampler.faceUv(1, 0, 0).face());
		assertEquals(PanoramaCubemapFace.LEFT, PanoramaCubemapSampler.faceUv(-1, 0, 0).face());
		assertEquals(PanoramaCubemapFace.UP, PanoramaCubemapSampler.faceUv(0, 1, 0).face());
		assertEquals(PanoramaCubemapFace.DOWN, PanoramaCubemapSampler.faceUv(0, -1, 0).face());
	}

	@Test
	void uvRange_IsNormalized() {
		PanoramaCubemapSampler.FaceUv uv = PanoramaCubemapSampler.faceUv(0.2, -0.5, 0.9);
		assertTrue(uv.u01() >= 0.0 && uv.u01() <= 1.0, "u01 out of range: " + uv.u01());
		assertTrue(uv.v01() >= 0.0 && uv.v01() <= 1.0, "v01 out of range: " + uv.v01());
	}

	@Test
	void uvOrientation_FrontFace() {
		// FRONT face:
		// +X should move right in the image (u increases).
		double uCenter = PanoramaCubemapSampler.faceUv(0, 0, 1).u01();
		double uRight = PanoramaCubemapSampler.faceUv(0.5, 0, 1).u01();
		assertTrue(uRight > uCenter, "Expected +X to increase u on FRONT");

		// +Y should move up in the world, which corresponds to smaller v01 (screen y goes down).
		double vCenter = PanoramaCubemapSampler.faceUv(0, 0, 1).v01();
		double vUp = PanoramaCubemapSampler.faceUv(0, 0.5, 1).v01();
		assertTrue(vUp < vCenter, "Expected +Y to decrease v on FRONT (image up)");
	}
}
