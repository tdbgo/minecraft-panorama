package kr.playcity.panorama.route;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PanoramaRouteSamplingTest {
	@Test
	void sampleSegment_FillsLargeMovementWithoutSpacingGaps() {
		PanoramaRoutePoint start = new PanoramaRoutePoint(0.0, 64.0, 0.0, 170.0f, 0.0f, false, "start");

		List<PanoramaRoutePoint> points = PanoramaRouteSampling.sampleSegment(
			start, 35.0, 64.0, 0.0, -170.0f, 10.0f, 10.0, 256);

		assertEquals(3, points.size());
		assertEquals(10.0, points.get(0).x(), 0.0001);
		assertEquals(20.0, points.get(1).x(), 0.0001);
		assertEquals(30.0, points.get(2).x(), 0.0001);
		assertEquals(187.1428f, points.get(2).yaw(), 0.001f);
	}

	@Test
	void sampleSegment_RespectsPerTickLimitAndCanContinueFromLastSample() {
		PanoramaRoutePoint start = new PanoramaRoutePoint(0.0, 64.0, 0.0, 0.0f, 0.0f, false, "start");
		List<PanoramaRoutePoint> first = PanoramaRouteSampling.sampleSegment(
			start, 100.0, 64.0, 0.0, 0.0f, 0.0f, 10.0, 3);
		List<PanoramaRoutePoint> second = PanoramaRouteSampling.sampleSegment(
			first.getLast(), 100.0, 64.0, 0.0, 0.0f, 0.0f, 10.0, 3);

		assertEquals(30.0, first.getLast().x(), 0.0001);
		assertEquals(60.0, second.getLast().x(), 0.0001);
	}
}
