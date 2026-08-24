package kr.playcity.panorama.route;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PanoramaRoute {
	public static final int MAX_POINTS = 50_000;
	private static final int MAX_NAME_LENGTH = 128;
	private static final int MAX_DIMENSION_LENGTH = 256;

	public String name = "route";
	public String dimension = "";
	// 0 = legacy (points are player feet positions, capture applies an eye offset)
	// 2 = points are camera eye positions (capture uses exact x/y/z)
	public int formatVersion = 0;
	public double spacingBlocks = 10.0;
	public long createdAtEpochMs = System.currentTimeMillis();
	public List<PanoramaRoutePoint> points = new ArrayList<>();

	public void normalize() {
		if (name == null || name.isBlank()) {
			name = "route";
		} else {
			name = limitLength(name.trim(), MAX_NAME_LENGTH);
		}
		dimension = (dimension == null) ? "" : limitLength(dimension.trim(), MAX_DIMENSION_LENGTH);
		if (!Double.isFinite(spacingBlocks)) {
			spacingBlocks = 10.0;
		}
		spacingBlocks = Math.max(1.0, spacingBlocks);
		if (points == null) {
			points = new ArrayList<>();
		}
		if (points.size() > MAX_POINTS) {
			throw new IllegalArgumentException("Route has too many points: " + points.size());
		}

		Set<String> usedIds = new HashSet<>();
		for (int i = 0; i < points.size(); i++) {
			PanoramaRoutePoint point = points.get(i);
			if (point == null) {
				points.remove(i--);
				continue;
			}
			if (!point.hasFinitePose()) {
				throw new IllegalArgumentException("Route point " + (i + 1) + " has a non-finite position or angle");
			}
			point = point.normalizedAngles();
			points.set(i, point.ensureId(usedIds));
		}
	}

	private static String limitLength(String value, int maxLength) {
		return value.length() <= maxLength ? value : value.substring(0, maxLength);
	}
}
