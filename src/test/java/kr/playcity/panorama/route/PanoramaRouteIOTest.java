package kr.playcity.panorama.route;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanoramaRouteIOTest {
	@Test
	void sanitizesTraversalAndWindowsDeviceNames() {
		assertEquals("route", PanoramaRouteIO.sanitizeFileBaseName(".."));
		assertEquals("a_b_c", PanoramaRouteIO.sanitizeFileBaseName("a/b\\c"));
		assertEquals("route_CON", PanoramaRouteIO.sanitizeFileBaseName("CON"));
		assertEquals("route_Lpt1.json", PanoramaRouteIO.sanitizeFileBaseName("Lpt1.json"));
	}

	@Test
	void normalizesCompatibilityCharactersBeforeFiltering() {
		assertEquals("a_b", PanoramaRouteIO.sanitizeFileBaseName("a／b"));
		assertEquals("safe_name", PanoramaRouteIO.sanitizeFileBaseName("safe\u202Ename"));
	}

	@Test
	void resolvedFileMustStayInsideDirectory() {
		Path root = Path.of("routes").toAbsolutePath().normalize();
		Path resolved = PanoramaRouteIO.resolveWithin(root, "safe.json");
		assertTrue(resolved.startsWith(root));
		assertThrows(IllegalArgumentException.class,
			() -> PanoramaRouteIO.resolveWithin(root, "../outside.json"));
	}
}
