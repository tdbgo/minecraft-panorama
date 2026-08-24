package kr.playcity.panorama.route;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public record PanoramaRouteCheckpoint(
	String routeName,
	String dimension,
	long routeCreatedAtEpochMs,
	int routePointCount,
	String routeFingerprint,
	int nextPointIndex,
	int capturedPanoramas,
	int passedRoutePoints,
	String captureRunId,
	long updatedAtEpochMs
) {
	public boolean matches(PanoramaRoute route) {
		return route != null
			&& route.createdAtEpochMs == routeCreatedAtEpochMs
			&& route.points.size() == routePointCount
			&& normalized(route.name).equals(normalized(routeName))
			&& normalized(route.dimension).equals(normalized(dimension))
			&& fingerprint(route).equals(normalized(routeFingerprint));
	}

	public static String fingerprint(PanoramaRoute route) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			update(digest, route == null ? "" : route.name);
			update(digest, route == null ? "" : route.dimension);
			if (route != null) {
				update(digest, Integer.toString(route.formatVersion));
				update(digest, Double.toString(route.spacingBlocks));
				for (PanoramaRoutePoint point : route.points) {
					update(digest, Double.toString(point.x()));
					update(digest, Double.toString(point.y()));
					update(digest, Double.toString(point.z()));
					update(digest, Float.toString(point.yaw()));
					update(digest, Float.toString(point.pitch()));
					update(digest, Boolean.toString(point.pass()));
					update(digest, point.id());
				}
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is unavailable", e);
		}
	}

	private static void update(MessageDigest digest, String value) {
		digest.update(normalized(value).getBytes(StandardCharsets.UTF_8));
		digest.update((byte) 0);
	}

	private static String normalized(String value) {
		return value == null ? "" : value.trim();
	}
}
