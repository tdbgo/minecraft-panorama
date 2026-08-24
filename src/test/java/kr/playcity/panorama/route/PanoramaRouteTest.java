package kr.playcity.panorama.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PanoramaRouteTest {
	@Test
	void normalizeRejectsNonFiniteRoutePoints() {
		PanoramaRoute route = new PanoramaRoute();
		route.points.add(new PanoramaRoutePoint(Double.NaN, 64.0, 0.0, 0.0f, 0.0f, false, "node_a"));

		assertThrows(IllegalArgumentException.class, route::normalize);
	}

	@Test
	void normalizeRepairsSpacingAndAngles() {
		PanoramaRoute route = new PanoramaRoute();
		route.spacingBlocks = Double.POSITIVE_INFINITY;
		route.points.add(new PanoramaRoutePoint(0.0, 64.0, 0.0, 540.0f, 120.0f, false, "node_a"));

		route.normalize();

		assertEquals(10.0, route.spacingBlocks);
		assertEquals(-180.0f, route.points.getFirst().yaw());
		assertEquals(90.0f, route.points.getFirst().pitch());
	}

	@Test
	void normalize_AssignsMissingIdsAndPreservesExistingOnes() {
		PanoramaRoute route = new PanoramaRoute();
		route.points.add(new PanoramaRoutePoint(0.0, 64.0, 0.0, 0.0f, 0.0f, false, null));
		route.points.add(new PanoramaRoutePoint(1.0, 64.0, 0.0, 90.0f, 0.0f, false, "custom-node"));

		route.normalize();

		assertNotNull(route.points.get(0).id());
		assertFalse(route.points.get(0).id().isBlank());
		assertEquals("custom-node", route.points.get(1).id());
	}
}
