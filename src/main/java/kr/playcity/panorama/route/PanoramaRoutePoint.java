package kr.playcity.panorama.route;

import kr.playcity.panorama.util.PanoramaIds;

import java.util.Set;

public record PanoramaRoutePoint(
	double x,
	double y,
	double z,
	float yaw,
	float pitch,
	boolean pass,
	String id
) {
	public PanoramaRoutePoint {
		id = (id == null || id.isBlank()) ? null : PanoramaIds.sanitizeStableId(id, "node");
	}

	public static PanoramaRoutePoint capture(double x, double y, double z, float yaw, float pitch, boolean pass) {
		return new PanoramaRoutePoint(x, y, z, yaw, pitch, pass, PanoramaIds.newRoutePointId());
	}

	public PanoramaRoutePoint withPass(boolean pass) {
		return new PanoramaRoutePoint(this.x, this.y, this.z, this.yaw, this.pitch, pass, this.id);
	}

	public boolean hasFinitePose() {
		return Double.isFinite(x)
			&& Double.isFinite(y)
			&& Double.isFinite(z)
			&& Float.isFinite(yaw)
			&& Float.isFinite(pitch);
	}

	public PanoramaRoutePoint normalizedAngles() {
		float normalizedYaw = yaw % 360.0f;
		if (normalizedYaw < -180.0f) {
			normalizedYaw += 360.0f;
		} else if (normalizedYaw >= 180.0f) {
			normalizedYaw -= 360.0f;
		}
		float normalizedPitch = Math.max(-90.0f, Math.min(90.0f, pitch));
		if (Float.compare(normalizedYaw, yaw) == 0 && Float.compare(normalizedPitch, pitch) == 0) {
			return this;
		}
		return new PanoramaRoutePoint(x, y, z, normalizedYaw, normalizedPitch, pass, id);
	}

	public PanoramaRoutePoint ensureId(Set<String> usedIds) {
		String stableId = this.id;
		if (stableId == null || stableId.isBlank() || usedIds.contains(stableId)) {
			do {
				stableId = PanoramaIds.newRoutePointId();
			} while (usedIds.contains(stableId));
		}
		usedIds.add(stableId);
		if (stableId.equals(this.id)) {
			return this;
		}
		return new PanoramaRoutePoint(this.x, this.y, this.z, this.yaw, this.pitch, this.pass, stableId);
	}
}
