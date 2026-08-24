package kr.playcity.panorama.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class PanoramaChunkCoverageTest {
	@Test
	void sampleOffsets_CoversCenterAndAllCardinalDirections() {
		List<PanoramaChunkCoverage.ChunkOffset> offsets = PanoramaChunkCoverage.sampleOffsets(8);

		assertTrue(offsets.contains(new PanoramaChunkCoverage.ChunkOffset(0, 0)));
		assertTrue(offsets.contains(new PanoramaChunkCoverage.ChunkOffset(8, 0)));
		assertTrue(offsets.contains(new PanoramaChunkCoverage.ChunkOffset(-8, 0)));
		assertTrue(offsets.contains(new PanoramaChunkCoverage.ChunkOffset(0, 8)));
		assertTrue(offsets.contains(new PanoramaChunkCoverage.ChunkOffset(0, -8)));
		assertEquals(offsets.size(), new HashSet<>(offsets).size());
	}

	@Test
	void sampleOffsets_CoversCompleteInnerArea() {
		List<PanoramaChunkCoverage.ChunkOffset> offsets = PanoramaChunkCoverage.sampleOffsets(8);

		for (int z = -2; z <= 2; z++) {
			for (int x = -2; x <= 2; x++) {
				assertTrue(offsets.contains(new PanoramaChunkCoverage.ChunkOffset(x, z)));
			}
		}
	}
}
