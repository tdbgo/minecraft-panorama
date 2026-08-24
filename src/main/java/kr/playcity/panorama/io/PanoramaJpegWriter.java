package kr.playcity.panorama.io;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

public final class PanoramaJpegWriter {
	private PanoramaJpegWriter() {
	}

	public static void writeJpg(NativeImage image, Path path, int quality) throws IOException {
		BufferedImage img = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int argb = image.getPixel(x, y);
				img.setRGB(x, y, argb & 0xFFFFFF);
			}
		}

		Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
		if (!writers.hasNext()) {
			throw new IOException("No JPG writer available");
		}

		ImageWriter writer = writers.next();
		ImageWriteParam params = writer.getDefaultWriteParam();
		if (params.canWriteCompressed()) {
			params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			params.setCompressionQuality(clamp(quality / 100.0f, 0.01f, 1.0f));
		}

		try (ImageOutputStream out = ImageIO.createImageOutputStream(Files.newOutputStream(path))) {
			writer.setOutput(out);
			writer.write(null, new IIOImage(img, null, null), params);
		} finally {
			writer.dispose();
		}
	}

	private static float clamp(float value, float min, float max) {
		if (value < min) {
			return min;
		}
		if (value > max) {
			return max;
		}
		return value;
	}
}
