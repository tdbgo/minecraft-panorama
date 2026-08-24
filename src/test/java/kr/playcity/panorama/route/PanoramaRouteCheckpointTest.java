package kr.playcity.panorama.route;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PanoramaRouteCheckpointTest {
	@Test
	void matches_RequiresSameRouteIdentityAndPointCount() {
		PanoramaRoute route = new PanoramaRoute();
		route.name = "main-road";
		route.dimension = "minecraft:overworld";
		route.createdAtEpochMs = 1234L;
		route.points.add(PanoramaRoutePoint.capture(0.0, 64.0, 0.0, 0.0f, 0.0f, false));
		PanoramaRouteCheckpoint checkpoint = new PanoramaRouteCheckpoint(
			"main-road", "minecraft:overworld", 1234L, 1,
			PanoramaRouteCheckpoint.fingerprint(route), 1, 1, 0, "run-test", 5678L);

		assertTrue(checkpoint.matches(route));
		route.points.add(PanoramaRoutePoint.capture(10.0, 64.0, 0.0, 0.0f, 0.0f, false));
		assertFalse(checkpoint.matches(route));
	}

	@Test
	void matches_RejectsEditedPointWithSamePointCount() {
		PanoramaRoute route = new PanoramaRoute();
		route.name = "main-road";
		route.createdAtEpochMs = 1234L;
		route.points.add(new PanoramaRoutePoint(0.0, 64.0, 0.0, 0.0f, 0.0f, false, "node-a"));
		PanoramaRouteCheckpoint checkpoint = new PanoramaRouteCheckpoint(
			"main-road", "", 1234L, 1, PanoramaRouteCheckpoint.fingerprint(route),
			0, 0, 0, "run-test", 5678L);

		route.points.set(0, new PanoramaRoutePoint(1.0, 64.0, 0.0, 0.0f, 0.0f, false, "node-a"));

		assertFalse(checkpoint.matches(route));
	}
}
