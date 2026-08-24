package kr.playcity.panorama.capture;

public enum PanoramaCubemapFace {
	FRONT,
	RIGHT,
	BACK,
	LEFT,
	UP,
	DOWN;

	public int index() {
		return ordinal();
	}
}
