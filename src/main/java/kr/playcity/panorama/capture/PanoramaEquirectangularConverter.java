package kr.playcity.panorama.capture;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * Converts 6 cubemap faces (FRONT/RIGHT/BACK/LEFT/UP/DOWN) to a 2:1 equirectangular image.
 *
 * The mapping uses camera-local direction vectors and {@link PanoramaCubemapSampler},
 * so capture-side face orientation and conversion-side sampling stay consistent.
 */
public final class PanoramaEquirectangularConverter {
	private static final double PI = Math.PI;
	private static final double TWO_PI = Math.PI * 2.0;

	private PanoramaEquirectangularConverter() {
	}

	public static NativeImage convert(NativeImage[] faces, int width, int height) {
		validateInput(faces, width, height);
		int faceSize = faces[0].getWidth();
		NativeImage output = new NativeImage(width, height, false);

		for (int y = 0; y < height; y++) {
			double v = (y + 0.5) / height;
			double latitude = (0.5 - v) * PI; // +PI/2(top, up) .. -PI/2(bottom, down)
			double cosLat = Math.cos(latitude);
			double sinLat = Math.sin(latitude);

			for (int x = 0; x < width; x++) {
				double u = (x + 0.5) / width;
				double longitude = (u - 0.5) * TWO_PI; // center=0(front), right side=+PI/2

				// Camera-local direction: +X right, +Y up, +Z front.
				double dirX = Math.sin(longitude) * cosLat;
				double dirY = sinLat;
				double dirZ = Math.cos(longitude) * cosLat;

				PanoramaCubemapSampler.FaceUv sample = PanoramaCubemapSampler.faceUv(dirX, dirY, dirZ);
				int srcX = clamp((int) (sample.u01() * faceSize), 0, faceSize - 1);
				int srcY = clamp((int) (sample.v01() * faceSize), 0, faceSize - 1);

				int color = faces[sample.face().index()].getPixel(srcX, srcY);
				output.setPixel(x, y, color);
			}
		}

		return output;
	}

	private static void validateInput(NativeImage[] faces, int width, int height) {
		if (faces == null || faces.length != PanoramaCubemapFace.values().length) {
			throw new IllegalArgumentException("Expected 6 cubemap faces");
		}
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException("Invalid output size");
		}

		int faceSize = -1;
		for (PanoramaCubemapFace face : PanoramaCubemapFace.values()) {
			NativeImage image = faces[face.index()];
			if (image == null) {
				throw new IllegalArgumentException("Missing cubemap face: " + face);
			}
			if (image.getWidth() != image.getHeight()) {
				throw new IllegalArgumentException("Cubemap face must be square: " + face);
			}
			if (faceSize < 0) {
				faceSize = image.getWidth();
			} else if (image.getWidth() != faceSize) {
				throw new IllegalArgumentException("All cubemap faces must have same dimensions");
			}
		}
	}

	private static int clamp(int value, int min, int max) {
		if (value < min) {
			return min;
		}
		if (value > max) {
			return max;
		}
		return value;
	}
}
