package kr.playcity.panorama.config;

public enum PanoramaImageFormat {
	PNG("png"),
	JPG("jpg");

	private final String extension;

	PanoramaImageFormat(String extension) {
		this.extension = extension;
	}

	public String extension() {
		return extension;
	}
}
