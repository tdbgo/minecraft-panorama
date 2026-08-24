package kr.playcity.panorama.metadata;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import kr.playcity.panorama.capture.PanoramaCaptureContext;
import kr.playcity.panorama.route.PanoramaRoutePoint;
import kr.playcity.panorama.util.PanoramaIds;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PanoramaMetadataContractTest {
	private static final Gson GSON = new Gson();

	@Test
	void routeContext_EmitsMapsNavigationContract() {
		PanoramaCaptureContext context = PanoramaCaptureContext.route(
			"run_20260813_a",
			"node_route_alpha_42",
			"route-alpha",
			42,
			100,
			"node_route_alpha_41",
			"node_route_alpha_43",
			14678.5,
			47.0,
			986.5
		);

		assertEquals("route", context.captureMode());
		assertEquals("route", context.navigationKind());
		assertEquals(true, context.isPathable());
		assertEquals(41, context.sequenceIndex());
		assertEquals("not_checked", context.quality().chunkReadiness());
		assertEquals("node_route_alpha_42", context.nodeId());
		assertEquals("node_route_alpha_41", context.previousNodeId());
		assertEquals("node_route_alpha_43", context.nextNodeId());
	}

	@Test
	void manualContext_IsAnIsolatedSpot() {
		PanoramaCaptureContext context = PanoramaCaptureContext.manual(
			"minecraft:overworld",
			14678.5,
			47.0,
			986.5
		);

		assertEquals("manual", context.captureMode());
		assertEquals("spot", context.navigationKind());
		assertEquals(false, context.isPathable());
		assertEquals(0, context.sequenceIndex());
		assertEquals("not_checked", context.quality().sceneReadiness());
		assertNull(context.routeName());
		assertNull(context.routePointNumber());
		assertNull(context.routePointCount());
		assertNull(context.previousNodeId());
		assertNull(context.nextNodeId());
	}

	@Test
	void splitRouteCapture_KeepsCrossBatchNeighborAliases() {
		PanoramaCaptureContext firstSegmentEnd = PanoramaCaptureContext.route(
			"run_segment_a", "node_route_alpha_42", "route-alpha", 42, 100,
			"node_route_alpha_41", "node_route_alpha_43", 14678.5, 47.0, 986.5
		);
		PanoramaCaptureContext secondSegmentStart = PanoramaCaptureContext.route(
			"run_segment_b", "node_route_alpha_43", "route-alpha", 43, 100,
			"node_route_alpha_42", "node_route_alpha_44", 14688.5, 47.0, 986.5
		);

		assertNotEquals(firstSegmentEnd.captureRunId(), secondSegmentStart.captureRunId());
		assertNotEquals(firstSegmentEnd.captureSegmentId(), secondSegmentStart.captureSegmentId());
		assertEquals(secondSegmentStart.nodeId(), firstSegmentEnd.nextNodeId());
		assertEquals(firstSegmentEnd.nodeId(), secondSegmentStart.previousNodeId());
	}

	@Test
	void routeContext_SeparatesRunSegmentAndRouteProgress() {
		PanoramaCaptureQuality quality = new PanoramaCaptureQuality(
			"ready", "ready", 3, 3, 0, 49, 3, 8, 0, 65, true, true, false);
		PanoramaCaptureContext context = PanoramaCaptureContext.route(
			"run_shared", "segment_resume_b", 0, "node_route_alpha_43", "route-alpha",
			43, 100, "node_route_alpha_42", "node_route_alpha_44", "route_fingerprint",
			420.5, 990.0, 14688.5, 47.0, 986.5, quality
		);

		assertEquals("run_shared", context.captureRunId());
		assertEquals("segment_resume_b", context.captureSegmentId());
		assertEquals(0, context.sequenceIndex());
		assertEquals("route_fingerprint", context.routeFingerprint());
		assertEquals(420.5, context.routeDistanceFromStart());
		assertEquals(990.0, context.routeTotalDistance());
		assertEquals("ready", context.quality().chunkReadiness());
	}

	@Test
	void independentlyRecordedRoute_UsesNewAliasesForMapsSpatialMatching() {
		PanoramaRoutePoint firstRoute = PanoramaRoutePoint.capture(14678.5, 47.0, 986.5, 90.0f, 0.0f, false);
		PanoramaRoutePoint secondRoute = PanoramaRoutePoint.capture(14678.5, 47.0, 986.5, 90.0f, 0.0f, false);

		assertNotEquals(firstRoute.id(), secondRoute.id());
	}

	@Test
	void sameRoutePointRecapture_KeepsAliasAndCreatesNewAssetAndRun() {
		String nodeId = "node_route_alpha_42";
		String firstCapturedAt = "2026-08-13T01:00:00Z";
		String secondCapturedAt = "2026-08-13T02:00:00Z";
		PanoramaCaptureContext first = PanoramaCaptureContext.route(
			"run_20260813_a", nodeId, "route-alpha", 42, 100,
			"node_route_alpha_41", "node_route_alpha_43", 14678.5, 47.0, 986.5
		);
		PanoramaCaptureContext second = PanoramaCaptureContext.route(
			"run_20260813_b", nodeId, "route-alpha", 42, 100,
			"node_route_alpha_41", "node_route_alpha_43", 14678.5, 47.0, 986.5
		);

		String firstPanoId = PanoramaIds.newPanoId(nodeId, firstCapturedAt);
		String secondPanoId = PanoramaIds.newPanoId(nodeId, secondCapturedAt);

		assertNotEquals(firstPanoId, secondPanoId);
		assertNotEquals(first.captureRunId(), second.captureRunId());
		assertEquals(first.nodeId(), second.nodeId());
		assertEquals(first.canonicalX(), second.canonicalX());
		assertEquals(first.canonicalY(), second.canonicalY());
		assertEquals(first.canonicalZ(), second.canonicalZ());
	}

	@Test
	void serializedMetadata_ContainsRequiredMapsFieldsAndOmitsSpotNeighbors() {
		PanoramaMetadata route = sampleMetadata(
			"pano_route_a",
			"node_route_alpha_42",
			"run_20260813_a",
			"route",
			"route-alpha",
			42,
			100,
			"node_route_alpha_41",
			"node_route_alpha_43",
			"2026-08-13T01:00:00Z"
		);
		JsonObject routeJson = GSON.toJsonTree(route).getAsJsonObject();

		assertEquals("pano_route_a", routeJson.get("panoId").getAsString());
		assertEquals("node_route_alpha_42", routeJson.get("nodeId").getAsString());
		assertEquals("run_20260813_a", routeJson.get("captureRunId").getAsString());
		assertEquals(2, routeJson.get("metadataSchemaVersion").getAsInt());
		assertEquals("panorama_capture", routeJson.get("producer").getAsString());
		assertEquals("capture-source", routeJson.get("nodeIdScope").getAsString());
		assertEquals("node_route_alpha_42", routeJson.get("sourceNodeId").getAsString());
		assertEquals("segment_test", routeJson.get("captureSegmentId").getAsString());
		assertEquals(0, routeJson.get("sequenceIndex").getAsInt());
		assertEquals("minecraft:overworld", routeJson.get("dimension").getAsString());
		assertEquals("route", routeJson.get("navigationKind").getAsString());
		assertEquals(true, routeJson.get("isPathable").getAsBoolean());
		assertEquals("2026-08-13T01:00:00Z", routeJson.get("capturedAt").getAsString());
		assertEquals(14678.5, routeJson.get("canonicalX").getAsDouble());
		assertEquals(47.0, routeJson.get("canonicalY").getAsDouble());
		assertEquals(986.5, routeJson.get("canonicalZ").getAsDouble());
		assertEquals(14678.5, routeJson.get("plannedX").getAsDouble());
		assertEquals("sequence-spatial", routeJson.get("spatialMatchHint").getAsString());
		assertEquals("ready", routeJson.getAsJsonObject("quality").get("sceneReadiness").getAsString());
		assertEquals("route-alpha", routeJson.get("routeName").getAsString());
		assertEquals(42, routeJson.get("routePointNumber").getAsInt());
		assertEquals(100, routeJson.get("routePointCount").getAsInt());
		assertEquals("node_route_alpha_41", routeJson.get("previousNodeId").getAsString());
		assertEquals("node_route_alpha_43", routeJson.get("nextNodeId").getAsString());
		assertEquals(90.0, routeJson.get("yaw").getAsDouble());
		assertEquals(0.0, routeJson.get("outputPitch").getAsDouble());
		assertEquals(true, routeJson.get("horizontalFixed").getAsBoolean());

		PanoramaMetadata spot = sampleMetadata(
			"pano_spot_c",
			"node_manual_example",
			"run_20260813_c",
			"spot",
			null,
			null,
			null,
			null,
			null,
			"2026-08-13T03:00:00Z"
		);
		JsonObject spotJson = GSON.toJsonTree(spot).getAsJsonObject();

		assertEquals("spot", spotJson.get("navigationKind").getAsString());
		assertEquals(false, spotJson.get("isPathable").getAsBoolean());
		assertFalse(spotJson.has("routeName"));
		assertFalse(spotJson.has("routePointNumber"));
		assertFalse(spotJson.has("routePointCount"));
		assertFalse(spotJson.has("previousNodeId"));
		assertFalse(spotJson.has("nextNodeId"));
	}

	private static PanoramaMetadata sampleMetadata(
		String panoId,
		String nodeId,
		String captureRunId,
		String navigationKind,
		String routeName,
		Integer routePointNumber,
		Integer routePointCount,
		String previousNodeId,
		String nextNodeId,
		String capturedAt
	) {
		return new PanoramaMetadata(
			2,
			"panorama_capture",
			"0.2.5",
			"PlayCity",
			"minecraft:overworld",
			14679,
			47,
			987,
			14678.5,
			47.0,
			986.5,
			90.0,
			5.0,
			0.0,
			360,
			"12:00",
			panoId,
			nodeId,
			nodeId,
			"capture-source",
			captureRunId,
			"segment_test",
			0,
			"route".equals(navigationKind) ? "route" : "manual",
			navigationKind,
			"route".equals(navigationKind),
			capturedAt,
			routeName,
			routePointNumber,
			routePointCount,
			previousNodeId,
			nextNodeId,
			"route".equals(navigationKind) ? "fingerprint_test" : null,
			"route".equals(navigationKind) ? 410.0 : null,
			"route".equals(navigationKind) ? 990.0 : null,
			14678.5,
			47.0,
			986.5,
			"route".equals(navigationKind) ? "sequence-spatial" : "spatial",
			new PanoramaCaptureQuality("ready", "ready", 3, 3, 0, 49, 3, 8, 0, 65, true, true, false),
			14678.5,
			47.0,
			986.5,
			true
		);
	}
}
