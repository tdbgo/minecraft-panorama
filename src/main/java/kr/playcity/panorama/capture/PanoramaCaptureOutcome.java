package kr.playcity.panorama.capture;

public record PanoramaCaptureOutcome(
	long sequence,
	boolean success,
	boolean cancelled,
	String nodeId,
	String message
) {
	public static PanoramaCaptureOutcome none() {
		return new PanoramaCaptureOutcome(0L, false, false, null, null);
	}
}
