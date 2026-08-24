package kr.playcity.panorama.route;

public enum PanoramaRouteCapturePhase {
	IDLE,
	MOVING,
	WAITING_SCENE,
	WAITING_CHUNKS,
	CAPTURING,
	SETTLING_SHADER,
	PAUSED_ERROR,
	FINISHED
}
