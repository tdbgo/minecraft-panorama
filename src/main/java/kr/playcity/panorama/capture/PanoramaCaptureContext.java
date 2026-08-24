package kr.playcity.panorama.capture;

import kr.playcity.panorama.metadata.PanoramaCaptureQuality;
import kr.playcity.panorama.util.PanoramaIds;

public record PanoramaCaptureContext(
	String captureMode,
	String navigationKind,
	String captureRunId,
	String captureSegmentId,
	Integer sequenceIndex,
	String nodeId,
	String routeName,
	Integer routePointNumber,
	Integer routePointCount,
	String previousNodeId,
	String nextNodeId,
	String routeFingerprint,
	Double routeDistanceFromStart,
	Double routeTotalDistance,
	double plannedX,
	double plannedY,
	double plannedZ,
	PanoramaCaptureQuality quality
) {
	public boolean isPathable() {
		return "route".equals(navigationKind);
	}

	public static PanoramaCaptureContext manual(String dimensionId, double x, double y, double z) {
		return new PanoramaCaptureContext(
			"manual",
			"spot",
			PanoramaIds.newCaptureRunId(),
			PanoramaIds.newCaptureSegmentId(),
			0,
			PanoramaIds.newManualNodeId(dimensionId, x, y, z),
			null,
			null,
			null,
			null,
			null,
			null,
			null,
			null,
			x,
			y,
			z,
			PanoramaCaptureQuality.unchecked()
		);
	}

	public static PanoramaCaptureContext route(
		String captureRunId,
		String captureSegmentId,
		int sequenceIndex,
		String nodeId,
		String routeName,
		int routePointNumber,
		int routePointCount,
		String previousNodeId,
		String nextNodeId,
		String routeFingerprint,
		double routeDistanceFromStart,
		double routeTotalDistance,
		double plannedX,
		double plannedY,
		double plannedZ,
		PanoramaCaptureQuality quality
	) {
		return new PanoramaCaptureContext(
			"route",
			"route",
			PanoramaIds.sanitizeStableId(captureRunId, "run"),
			PanoramaIds.sanitizeStableId(captureSegmentId, "segment"),
			Math.max(0, sequenceIndex),
			PanoramaIds.sanitizeStableId(nodeId, "node"),
			routeName == null || routeName.isBlank() ? "route" : routeName.trim(),
			routePointNumber,
			routePointCount,
			previousNodeId,
			nextNodeId,
			routeFingerprint,
			Math.max(0.0, routeDistanceFromStart),
			Math.max(0.0, routeTotalDistance),
			plannedX,
			plannedY,
			plannedZ,
			quality == null ? PanoramaCaptureQuality.unchecked() : quality
		);
	}

	public static PanoramaCaptureContext route(
		String captureRunId,
		String nodeId,
		String routeName,
		int routePointNumber,
		int routePointCount,
		String previousNodeId,
		String nextNodeId,
		double plannedX,
		double plannedY,
		double plannedZ
	) {
		return route(
			captureRunId,
			PanoramaIds.newCaptureSegmentId(),
			Math.max(0, routePointNumber - 1),
			nodeId,
			routeName,
			routePointNumber,
			routePointCount,
			previousNodeId,
			nextNodeId,
			null,
			Math.max(0, routePointNumber - 1),
			Math.max(0, routePointCount - 1),
			plannedX,
			plannedY,
			plannedZ,
			PanoramaCaptureQuality.unchecked()
		);
	}

	// Legacy aliases retained for schema v1 consumers.
	public double canonicalX() {
		return plannedX;
	}

	public double canonicalY() {
		return plannedY;
	}

	public double canonicalZ() {
		return plannedZ;
	}
}
