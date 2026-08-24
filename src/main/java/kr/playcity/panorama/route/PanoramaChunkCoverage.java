package kr.playcity.panorama.route;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class PanoramaChunkCoverage {
	private static final int INNER_RADIUS = 2;
	private static final int DIRECTION_SAMPLES = 16;

	private PanoramaChunkCoverage() {
	}

	public static List<ChunkOffset> sampleOffsets(int requestedRadius) {
		int radius = Math.max(0, requestedRadius);
		Set<ChunkOffset> offsets = new LinkedHashSet<>();
		int inner = Math.min(INNER_RADIUS, radius);
		for (int z = -inner; z <= inner; z++) {
			for (int x = -inner; x <= inner; x++) {
				offsets.add(new ChunkOffset(x, z));
			}
		}

		if (radius > inner) {
			for (int i = 0; i < DIRECTION_SAMPLES; i++) {
				double angle = (Math.PI * 2.0 * i) / DIRECTION_SAMPLES;
				int x = (int) Math.round(Math.cos(angle) * radius);
				int z = (int) Math.round(Math.sin(angle) * radius);
				offsets.add(new ChunkOffset(x, z));
			}
		}

		return List.copyOf(new ArrayList<>(offsets));
	}

	public record ChunkOffset(int x, int z) {
	}
}
