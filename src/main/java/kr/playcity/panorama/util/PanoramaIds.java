package kr.playcity.panorama.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.UUID;

public final class PanoramaIds {
	private PanoramaIds() {
	}

	public static String newRoutePointId() {
		return "node_" + randomToken(12);
	}

	public static String newCaptureRunId() {
		return "run_" + Long.toString(System.currentTimeMillis(), 36) + "_" + randomToken(8);
	}

	public static String newCaptureSegmentId() {
		return "segment_" + Long.toString(System.currentTimeMillis(), 36) + "_" + randomToken(8);
	}

	public static String newPanoId(String nodeId, String capturedAtIso) {
		String base = sanitizeStableId(nodeId, "node");
		return "pano_" + base + "_" + shortHash(base + "|" + capturedAtIso);
	}

	public static String newManualNodeId(String dimensionId, double x, double y, double z) {
		long snappedX = Math.round(x);
		long snappedY = Math.round(y);
		long snappedZ = Math.round(z);
		String basis = normalizeNullable(dimensionId) + "|" + snappedX + "|" + snappedY + "|" + snappedZ;
		return "node_manual_" + shortHash(basis);
	}

	public static String sanitizeStableId(String value, String fallbackPrefix) {
		String trimmed = normalizeNullable(value);
		if (trimmed.isEmpty()) {
			return fallbackPrefix + "_" + randomToken(10);
		}

		StringBuilder out = new StringBuilder(trimmed.length());
		for (int i = 0; i < trimmed.length(); i++) {
			char c = trimmed.charAt(i);
			if ((c >= 'a' && c <= 'z')
				|| (c >= 'A' && c <= 'Z')
				|| (c >= '0' && c <= '9')
				|| c == '_'
				|| c == '-') {
				out.append(c);
			} else {
				out.append('_');
			}
		}

		String sanitized = out.toString().toLowerCase(Locale.ROOT);
		while (sanitized.contains("__")) {
			sanitized = sanitized.replace("__", "_");
		}
		sanitized = sanitized.replaceAll("^_+", "");
		sanitized = sanitized.replaceAll("_+$", "");
		if (sanitized.isEmpty()) {
			return fallbackPrefix + "_" + randomToken(10);
		}
		return sanitized;
	}

	private static String normalizeNullable(String value) {
		return value == null ? "" : value.trim();
	}

	private static String randomToken(int length) {
		String token = UUID.randomUUID().toString().replace("-", "");
		return token.substring(0, Math.min(length, token.length()));
	}

	private static String shortHash(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
			StringBuilder out = new StringBuilder(12);
			for (int i = 0; i < 6; i++) {
				out.append(String.format(Locale.ROOT, "%02x", hash[i]));
			}
			return out.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}
}
