package kr.playcity.panorama.config;

import java.util.Objects;

public final class PanoramaConfig {
	public int coverage = 360;
	public int width = 4096;
	public PanoramaImageFormat format = PanoramaImageFormat.PNG;
	public int jpgQuality = 80;
	public boolean debugDumpCubemapFaces = false;
	public int routeShaderSettleLevel = 2;
	public boolean routeAutoTeleport = true;
	public boolean routeWaitForChunks = true;
	public boolean routeCameraOnly = false;
	public boolean routeCameraWarmup = true;
	public int routeChunkRadius = 8;

	public PanoramaConfig() {
	}

	public PanoramaConfig(PanoramaConfig other) {
		this.coverage = other.coverage;
		this.width = other.width;
		this.format = other.format;
		this.jpgQuality = other.jpgQuality;
		this.debugDumpCubemapFaces = other.debugDumpCubemapFaces;
		this.routeShaderSettleLevel = other.routeShaderSettleLevel;
		this.routeAutoTeleport = other.routeAutoTeleport;
		this.routeWaitForChunks = other.routeWaitForChunks;
		this.routeCameraOnly = other.routeCameraOnly;
		this.routeCameraWarmup = other.routeCameraWarmup;
		this.routeChunkRadius = other.routeChunkRadius;
	}

	public PanoramaConfig sanitized() {
		PanoramaConfig copy = new PanoramaConfig(this);

		copy.coverage = (copy.coverage == 180) ? 180 : 360;

		int minWidth = 512;
		int maxWidth = 16384;
		copy.width = clamp(copy.width, minWidth, maxWidth);
		copy.width = (copy.width / 4) * 4;
		if (copy.width < minWidth) {
			copy.width = minWidth;
		}

		copy.format = Objects.requireNonNullElse(copy.format, PanoramaImageFormat.PNG);
		copy.jpgQuality = clamp(copy.jpgQuality, 1, 100);
		copy.debugDumpCubemapFaces = copy.debugDumpCubemapFaces;
		copy.routeShaderSettleLevel = clamp(copy.routeShaderSettleLevel, 0, 3);
		copy.routeChunkRadius = clamp(copy.routeChunkRadius, 2, 16);

		return copy;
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

	public int height() {
		return width / 2;
	}

	public int cubemapFaceSize() {
		return width / 4;
	}

	public long routeShaderSettleMinMs() {
		return switch (routeShaderSettleLevel) {
			case 0 -> 0L;
			case 1 -> 250L;
			case 2 -> 500L;
			case 3 -> 1_000L;
			default -> 500L;
		};
	}

	public int routeShaderSettleWorldRenders() {
		return switch (routeShaderSettleLevel) {
			case 0 -> 0;
			case 1 -> 2;
			case 2 -> 3;
			case 3 -> 5;
			default -> 3;
		};
	}
}
