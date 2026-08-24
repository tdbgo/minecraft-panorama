package kr.playcity.panorama.route;

import java.util.ArrayList;
import java.util.List;

public final class PanoramaRouteSampling {
	private PanoramaRouteSampling() {
	}

	public static List<PanoramaRoutePoint> sampleSegment(
		PanoramaRoutePoint start,
		double endX,
		double endY,
		double endZ,
		float endYaw,
		float endPitch,
		double spacing,
		int limit
	) {
		if (start == null || !Double.isFinite(spacing) || spacing < 1.0 || limit <= 0) {
			return List.of();
		}

		double dx = endX - start.x();
		double dy = endY - start.y();
		double dz = endZ - start.z();
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (!Double.isFinite(distance) || distance < spacing) {
			return List.of();
		}

		int count = Math.min(limit, (int) Math.floor(distance / spacing));
		List<PanoramaRoutePoint> sampled = new ArrayList<>(count);
		float yawDelta = wrapDegrees(endYaw - start.yaw());
		for (int i = 1; i <= count; i++) {
			double travelled = spacing * i;
			double t = Math.min(1.0, travelled / distance);
			sampled.add(PanoramaRoutePoint.capture(
				start.x() + dx * t,
				start.y() + dy * t,
				start.z() + dz * t,
				start.yaw() + yawDelta * (float) t,
				start.pitch() + (endPitch - start.pitch()) * (float) t,
				false
			));
		}
		return List.copyOf(sampled);
	}

	private static float wrapDegrees(float degrees) {
		float wrapped = degrees % 360.0f;
		if (wrapped >= 180.0f) {
			wrapped -= 360.0f;
		}
		if (wrapped < -180.0f) {
			wrapped += 360.0f;
		}
		return wrapped;
	}
}
