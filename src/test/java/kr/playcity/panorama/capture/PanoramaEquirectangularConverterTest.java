package kr.playcity.panorama.capture;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PanoramaEquirectangularConverterTest {
	@Test
	void mapsCanonicalDirectionsToExpectedFaces() {
		int faceSize = 8;
		NativeImage[] faces = new NativeImage[PanoramaCubemapFace.values().length];
		for (PanoramaCubemapFace face : PanoramaCubemapFace.values()) {
			faces[face.index()] = solidFace(faceSize, colorFor(face));
		}

		int width = 16;
		int height = 8;
		NativeImage pano = PanoramaEquirectangularConverter.convert(faces, width, height);
		try {
			int y = height / 2;
			assertEquals(colorFor(PanoramaCubemapFace.FRONT), pano.getPixel(width / 2, y));
			assertEquals(colorFor(PanoramaCubemapFace.RIGHT), pano.getPixel((width * 3) / 4, y));
			assertEquals(colorFor(PanoramaCubemapFace.LEFT), pano.getPixel(width / 4, y));
			assertEquals(colorFor(PanoramaCubemapFace.BACK), pano.getPixel(0, y));

			assertEquals(colorFor(PanoramaCubemapFace.UP), pano.getPixel(width / 2, 0));
			assertEquals(colorFor(PanoramaCubemapFace.DOWN), pano.getPixel(width / 2, height - 1));
		} finally {
			pano.close();
			for (NativeImage face : faces) {
				face.close();
			}
		}
	}

	private static NativeImage solidFace(int size, int color) {
		NativeImage image = new NativeImage(size, size, false);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, color);
			}
		}
		return image;
	}

	private static int colorFor(PanoramaCubemapFace face) {
		return switch (face) {
			case FRONT -> 0xFFFF0000;
			case RIGHT -> 0xFF00FF00;
			case BACK -> 0xFF0000FF;
			case LEFT -> 0xFFFFFF00;
			case UP -> 0xFFFF00FF;
			case DOWN -> 0xFF00FFFF;
		};
	}
}
