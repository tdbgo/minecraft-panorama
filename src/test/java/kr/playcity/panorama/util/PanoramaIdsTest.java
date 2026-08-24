package kr.playcity.panorama.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PanoramaIdsTest {
	@Test
	void manualNodeId_IsStableWithinHalfBlockBucket() {
		String a = PanoramaIds.newManualNodeId("minecraft:overworld", 10.12, 64.24, -5.13);
		String b = PanoramaIds.newManualNodeId("minecraft:overworld", 10.19, 64.26, -5.09);
		assertEquals(a, b);
	}

	@Test
	void manualNodeId_ChangesAcrossDifferentBuckets() {
		String a = PanoramaIds.newManualNodeId("minecraft:overworld", 10.12, 64.24, -5.13);
		String b = PanoramaIds.newManualNodeId("minecraft:overworld", 10.88, 64.24, -5.13);
		assertNotEquals(a, b);
	}

	@Test
	void panoId_HasReadablePrefix() {
		String panoId = PanoramaIds.newPanoId("node_test", "2026-03-10T10:20:30Z");
		assertTrue(panoId.startsWith("pano_node_test_"));
	}
}
