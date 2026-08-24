package kr.playcity.panorama.capture;

/**
 * Pure-math cubemap sampling helper used by {@link PanoramaEquirectangularConverter}.
 * Keeps mapping logic testable without requiring Minecraft/LWJGL native image I/O.
 */
public final class PanoramaCubemapSampler {
	private PanoramaCubemapSampler() {
	}

	public record FaceUv(PanoramaCubemapFace face, double u01, double v01) {
	}

	public static FaceUv faceUv(double x, double y, double z) {
		// Canonical cubemap sampling in camera-local coordinates:
		// +X = right, +Y = up, +Z = forward (FRONT).
		//
		// Each face has an explicit view basis (Forward/Right/Up), so we don't rely on ad-hoc sign flips.
		// v is computed in screen space (down is +v), hence the leading minus in v calculation.
		double absX = Math.abs(x);
		double absY = Math.abs(y);
		double absZ = Math.abs(z);

		PanoramaCubemapFace face;
		double forwardX;
		double forwardY;
		double forwardZ;
		double rightX;
		double rightY;
		double rightZ;
		double upX;
		double upY;
		double upZ;

		if (absZ >= absX && absZ >= absY) {
			if (z >= 0) {
				face = PanoramaCubemapFace.FRONT;
				forwardX = 0.0;
				forwardY = 0.0;
				forwardZ = 1.0;
				rightX = 1.0;
				rightY = 0.0;
				rightZ = 0.0;
				upX = 0.0;
				upY = 1.0;
				upZ = 0.0;
			} else {
				face = PanoramaCubemapFace.BACK;
				forwardX = 0.0;
				forwardY = 0.0;
				forwardZ = -1.0;
				rightX = -1.0;
				rightY = 0.0;
				rightZ = 0.0;
				upX = 0.0;
				upY = 1.0;
				upZ = 0.0;
			}
		} else if (absX >= absY) {
			if (x >= 0) {
				face = PanoramaCubemapFace.RIGHT;
				forwardX = 1.0;
				forwardY = 0.0;
				forwardZ = 0.0;
				rightX = 0.0;
				rightY = 0.0;
				rightZ = -1.0;
				upX = 0.0;
				upY = 1.0;
				upZ = 0.0;
			} else {
				face = PanoramaCubemapFace.LEFT;
				forwardX = -1.0;
				forwardY = 0.0;
				forwardZ = 0.0;
				rightX = 0.0;
				rightY = 0.0;
				rightZ = 1.0;
				upX = 0.0;
				upY = 1.0;
				upZ = 0.0;
			}
		} else {
			if (y >= 0) {
				face = PanoramaCubemapFace.UP;
				forwardX = 0.0;
				forwardY = 1.0;
				forwardZ = 0.0;
				rightX = 1.0;
				rightY = 0.0;
				rightZ = 0.0;
				// With pitch -90, camera "up" points towards -Z (so the top of the UP face is -Z).
				upX = 0.0;
				upY = 0.0;
				upZ = -1.0;
			} else {
				face = PanoramaCubemapFace.DOWN;
				forwardX = 0.0;
				forwardY = -1.0;
				forwardZ = 0.0;
				rightX = 1.0;
				rightY = 0.0;
				rightZ = 0.0;
				// With pitch +90, camera "up" points towards +Z (so the top of the DOWN face is +Z).
				upX = 0.0;
				upY = 0.0;
				upZ = 1.0;
			}
		}

		double major = x * forwardX + y * forwardY + z * forwardZ;
		if (major == 0.0) {
			major = 1.0e-9;
		}

		double u = (x * rightX + y * rightY + z * rightZ) / major;
		double v = -(x * upX + y * upY + z * upZ) / major;

		double u01 = (u + 1.0) * 0.5;
		double v01 = (v + 1.0) * 0.5;

		return new FaceUv(face, u01, v01);
	}
}
