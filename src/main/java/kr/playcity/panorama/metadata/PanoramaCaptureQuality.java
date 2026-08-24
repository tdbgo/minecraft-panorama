package kr.playcity.panorama.metadata;

public record PanoramaCaptureQuality(
	String sceneReadiness,
	String chunkReadiness,
	int sceneStableChecks,
	Integer sceneRadius,
	Integer sceneMissingChunks,
	Integer sceneTotalChunks,
	int chunkStableChecks,
	Integer chunkRadius,
	Integer chunkMissingChunks,
	Integer chunkTotalChunks,
	boolean panoramaCoverageChecked,
	boolean teleportedToTarget,
	boolean cameraOnly
) {
	public static PanoramaCaptureQuality unchecked() {
		return new PanoramaCaptureQuality(
			"not_checked",
			"not_checked",
			0,
			null,
			null,
			null,
			0,
			null,
			null,
			null,
			false,
			false,
			false
		);
	}
}
