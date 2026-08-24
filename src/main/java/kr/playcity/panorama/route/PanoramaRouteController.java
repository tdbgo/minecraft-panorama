package kr.playcity.panorama.route;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.capture.PanoramaCaptureContext;
import kr.playcity.panorama.capture.PanoramaCaptureOutcome;
import kr.playcity.panorama.config.PanoramaConfig;
import kr.playcity.panorama.metadata.PanoramaCaptureQuality;
import kr.playcity.panorama.util.PanoramaIds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Method;
import java.util.Objects;

public final class PanoramaRouteController {
	private PanoramaRoute route = new PanoramaRoute();

	private boolean recording = false;
	private boolean routeCaptureActive = false;
	private int routeCaptureIndex = 0;
	private String routeCaptureRunId;
	private String routeCaptureSegmentId;
	private int routeCaptureSequenceIndex = 0;
	private long lastStatusMessageMs = 0L;
	private PanoramaRouteCapturePhase routeCapturePhase = PanoramaRouteCapturePhase.IDLE;
	private Component routeCaptureStatus = Component.translatable("text.panorama_capture.route.status.idle");
	private int processedRoutePoints = 0;
	private int capturedPanoramas = 0;
	private int passedRoutePoints = 0;
	private int pendingCaptureIndex = -1;
	private long pendingOutcomeSequence = 0L;
	private String pendingNodeId;
	private boolean routeCaptureBlocked = false;
	private String routeCaptureError;

	private static final double NEARBY_POINT_TOGGLE_RADIUS = 6.0;
	private static final int MAX_INTERPOLATED_POINTS_PER_TICK = 256;

	private boolean autoMoveEnabled = true;
	private boolean chunkWaitEnabled = true;
	private boolean cameraOnlyModeEnabled = false;
	private boolean cameraOnlyWarmupEnabled = true;
	private int chunkWaitRequestedRadius = 8;

	private static final long CHUNK_WAIT_CHECK_INTERVAL_MS = 250L;
	private static final long CHUNK_WAIT_TIMEOUT_MS = 30_000L;
	private static final int CHUNK_WAIT_STABLE_CHECKS_REQUIRED = 3;
	private static final int CHUNK_WAIT_MAX_RADIUS = 64;

	private int chunkWaitTargetIndex = -1;
	private long chunkWaitStartMs = 0L;
	private long chunkWaitLastCheckMs = 0L;
	private int chunkWaitRadius = -1;
	private int chunkWaitStableChecks = 0;
	private int chunkWaitLastMissing = 0;
	private int chunkWaitLastTotal = 0;
	private int chunkWaitClientViewDistance = 0;
	private int chunkWaitServerRadius = 0;

	private static final long TELEPORT_RETRY_INTERVAL_MS = 5_000L;
	private static final int TELEPORT_MAX_ATTEMPTS = 3;
	private static final double TELEPORT_MIN_DISTANCE_BLOCKS = 0.75;
	private int lastTeleportTargetIndex = -1;
	private long lastTeleportMs = 0L;
	private int teleportAttempts = 0;

	// Route point coordinates are treated like player position (tppos-style). Camera uses an eye offset to avoid floor clipping.
	private static final double CAMERA_EYE_OFFSET_BLOCKS = 1.62;

	private static final long CAMERA_WARMUP_MIN_MS = 750L;
	private static final long CAMERA_WARMUP_MAX_MS = 3_000L;
	private int cameraWarmupTargetIndex = -1;
	private long cameraWarmupStartMs = 0L;

	private static final long SCENE_WARMUP_CHECK_INTERVAL_MS = 250L;
	private static final long SCENE_WARMUP_TIMEOUT_MS = 12_000L;
	private static final int SCENE_WARMUP_STABLE_CHECKS_REQUIRED = 3;
	private static final int SCENE_WARMUP_MAX_RADIUS = 3;
	private static final double SCENE_WARMUP_POSITION_EPSILON = 0.35;

	private int sceneWarmupTargetIndex = -1;
	private int sceneWarmupCompletedTargetIndex = -1;
	private long sceneWarmupStartMs = 0L;
	private long sceneWarmupLastCheckMs = 0L;
	private int sceneWarmupStableChecks = 0;
	private int sceneWarmupRadius = -1;
	private int sceneWarmupLastMissing = 0;
	private int sceneWarmupLastTotal = 0;
	private boolean sceneWarmupTriggeredByTeleport = false;
	private boolean sceneGeometryInvalidated = false;
	private double sceneWarmupLastPlayerX = Double.NaN;
	private double sceneWarmupLastPlayerY = Double.NaN;
	private double sceneWarmupLastPlayerZ = Double.NaN;

	public PanoramaRoute getRoute() {
		return route;
	}

	public boolean isRecording() {
		return recording;
	}

	public boolean isRouteCaptureActive() {
		return routeCaptureActive;
	}

	public boolean isRouteCaptureBlocked() {
		return routeCaptureBlocked;
	}

	public PanoramaRouteCapturePhase routeCapturePhase() {
		return routeCapturePhase;
	}

	public Component routeCaptureStatusText() {
		return routeCaptureStatus;
	}

	public Component routeCaptureProgressText() {
		return Component.translatable(
			"text.panorama_capture.route.progress",
			processedRoutePoints,
			route.points.size(),
			capturedPanoramas,
			passedRoutePoints
		);
	}

	public int routeCaptureIndex() {
		return routeCaptureIndex;
	}

	public int selectedRouteIndex() {
		if (route.points.isEmpty()) {
			return -1;
		}
		return Mth.clamp(routeCaptureIndex, 0, route.points.size() - 1);
	}

	public PanoramaRoutePoint selectedRoutePoint() {
		int index = selectedRouteIndex();
		if (index < 0) {
			return null;
		}
		return route.points.get(index);
	}

	public Component selectedRouteStatusText() {
		PanoramaRoutePoint point = selectedRoutePoint();
		if (point == null) {
			return Component.translatable("text.panorama_capture.route.target.none");
		}

		String statusKey = routeCaptureActive
			? "text.panorama_capture.route.target.active"
			: "text.panorama_capture.route.target.selected";
		String kindKey = point.pass()
			? "text.panorama_capture.route.target.kind.pass"
			: "text.panorama_capture.route.target.kind.capture";
		return Component.translatable(statusKey, selectedRouteIndex() + 1, route.points.size(), Component.translatable(kindKey));
	}

	public boolean isAutoMoveEnabled() {
		return autoMoveEnabled;
	}

	public boolean isChunkWaitEnabled() {
		return chunkWaitEnabled;
	}

	public boolean isCameraOnlyModeEnabled() {
		return cameraOnlyModeEnabled;
	}

	public boolean isCameraOnlyWarmupEnabled() {
		return cameraOnlyWarmupEnabled;
	}

	public int chunkWaitRequestedRadius() {
		return chunkWaitRequestedRadius;
	}

	public void applyConfig(PanoramaConfig config) {
		PanoramaConfig safe = config == null ? new PanoramaConfig() : config.sanitized();
		this.autoMoveEnabled = safe.routeAutoTeleport;
		this.chunkWaitEnabled = safe.routeWaitForChunks;
		this.cameraOnlyModeEnabled = safe.routeCameraOnly;
		this.cameraOnlyWarmupEnabled = safe.routeCameraWarmup;
		this.chunkWaitRequestedRadius = safe.routeChunkRadius;
	}

	public void toggleAutoMove(Minecraft client) {
		this.autoMoveEnabled = !this.autoMoveEnabled;
		send(client, Component.translatable(this.autoMoveEnabled
			? "text.panorama_capture.route.auto_teleport.on"
			: "text.panorama_capture.route.auto_teleport.off"));
		if (!this.autoMoveEnabled) {
			stopAutoMove(client);
		}
		persistRouteOptions();
	}

	public void toggleChunkWait(Minecraft client) {
		this.chunkWaitEnabled = !this.chunkWaitEnabled;
		send(client, Component.translatable(this.chunkWaitEnabled
			? "text.panorama_capture.route.chunk_wait.on"
			: "text.panorama_capture.route.chunk_wait.off"));
		resetChunkWait();
		persistRouteOptions();
	}

	public void toggleCameraOnlyMode(Minecraft client) {
		this.cameraOnlyModeEnabled = !this.cameraOnlyModeEnabled;
		send(client, Component.translatable(this.cameraOnlyModeEnabled
			? "text.panorama_capture.route.camera_only.on"
			: "text.panorama_capture.route.camera_only.off"));
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		stopAutoMove(client);
		persistRouteOptions();
	}

	public void toggleCameraOnlyWarmup(Minecraft client) {
		this.cameraOnlyWarmupEnabled = !this.cameraOnlyWarmupEnabled;
		send(client, Component.translatable(this.cameraOnlyWarmupEnabled
			? "text.panorama_capture.route.camera_warmup.on"
			: "text.panorama_capture.route.camera_warmup.off"));
		resetCameraWarmup();
		persistRouteOptions();
	}

	public void cycleChunkWaitRadius(Minecraft client) {
		this.chunkWaitRequestedRadius = switch (this.chunkWaitRequestedRadius) {
			case 2, 3, 4 -> 6;
			case 5, 6, 7, 8 -> 12;
			default -> 4;
		};
		resetChunkWait();
		persistRouteOptions();
		send(client, Component.translatable("text.panorama_capture.route.chunk_radius.changed", this.chunkWaitRequestedRadius));
	}

	public void setRoute(PanoramaRoute route) {
		this.route = Objects.requireNonNullElseGet(route, PanoramaRoute::new);
		this.route.normalize();
		this.recording = false;
		this.routeCaptureActive = false;
		this.routeCaptureIndex = 0;
		this.routeCaptureRunId = null;
		this.routeCaptureSegmentId = null;
		this.routeCaptureSequenceIndex = 0;
		resetCaptureProgress(PanoramaRouteCapturePhase.IDLE,
			Component.translatable("text.panorama_capture.route.status.idle"));
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		resetSceneWarmup();
		stopAutoMove(Minecraft.getInstance());
	}

	public void startRecording(Minecraft client, double spacingBlocks) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		if (isRouteMutationBlocked(client)) {
			return;
		}
		this.routeCaptureActive = false;
		stopAutoMove(client);
		this.route = new PanoramaRoute();
		this.route.formatVersion = 2;
		this.route.dimension = client.level.dimension().identifier().toString();
		this.route.spacingBlocks = Math.max(1.0, spacingBlocks);
		this.route.normalize();
		this.recording = true;
		addPointNow(client);
		send(client, Component.translatable("text.panorama_capture.route.recording.started"));
	}

	public void stopRecording(Minecraft client) {
		this.recording = false;
		if (!route.points.isEmpty()) {
			this.routeCaptureIndex = 0;
		}
		send(client, Component.translatable("text.panorama_capture.route.recording.stopped", route.points.size()));
	}

	public void clear(Minecraft client) {
		if (isRouteMutationBlocked(client)) {
			return;
		}
		this.route.points.clear();
		this.recording = false;
		this.routeCaptureActive = false;
		this.routeCaptureIndex = 0;
		this.routeCaptureRunId = null;
		this.routeCaptureSegmentId = null;
		this.routeCaptureSequenceIndex = 0;
		resetCaptureProgress(PanoramaRouteCapturePhase.IDLE,
			Component.translatable("text.panorama_capture.route.status.idle"));
		try {
			PanoramaRouteIO.deleteCheckpoint(route.name);
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to delete route checkpoint", e);
		}
		send(client, Component.translatable("text.panorama_capture.route.cleared"));
	}

	public void addPointNow(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		if (isRouteMutationBlocked(client)) {
			return;
		}
		LocalPlayer player = client.player;
		if (route.formatVersion >= 2) {
			// Save camera-eye coordinates for deterministic capture (no implicit offsets).
			route.points.add(PanoramaRoutePoint.capture(player.getX(), player.getEyeY(), player.getZ(), player.getYRot(), player.getXRot(), false));
		} else {
			// Legacy: save player feet position (older route files).
			route.points.add(PanoramaRoutePoint.capture(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(), false));
		}
		routeCaptureIndex = Math.max(0, route.points.size() - 1);
	}

	public void undoLast(Minecraft client) {
		if (isRouteMutationBlocked(client)) {
			return;
		}
		if (route.points.isEmpty()) {
			return;
		}
		route.points.remove(route.points.size() - 1);
		if (routeCaptureIndex > route.points.size()) {
			routeCaptureIndex = route.points.size();
		}
		send(client, Component.translatable("text.panorama_capture.route.point.removed_last", route.points.size()));
	}

	public void removeNearest(Minecraft client) {
		if (client == null || client.player == null || route.points.isEmpty()) {
			return;
		}
		if (isRouteMutationBlocked(client)) {
			return;
		}

		Vec3 playerPos = currentRouteReferencePos(client);
		int nearestIndex = findNearestPointIndex(playerPos);
		if (nearestIndex < 0) {
			send(client, Component.translatable("text.panorama_capture.route.point.none_nearby"));
			return;
		}

		PanoramaRoutePoint removed = route.points.remove(nearestIndex);
		if (routeCaptureIndex > nearestIndex) {
			routeCaptureIndex = Math.max(0, routeCaptureIndex - 1);
		} else if (routeCaptureIndex > route.points.size()) {
			routeCaptureIndex = route.points.size();
		}

		send(client, Component.translatable("text.panorama_capture.route.point.removed",
			nearestIndex + 1,
			Component.translatable(removed.pass()
				? "text.panorama_capture.route.target.kind.pass"
				: "text.panorama_capture.route.target.kind.capture")));
	}

	public void togglePassLast(Minecraft client) {
		if (isRouteMutationBlocked(client)) {
			return;
		}
		if (route.points.isEmpty()) {
			return;
		}
		int idx = route.points.size() - 1;
		PanoramaRoutePoint prev = route.points.get(idx);
		route.points.set(idx, prev.withPass(!prev.pass()));
		send(client, Component.translatable("text.panorama_capture.route.point.changed",
			idx + 1,
			Component.translatable(route.points.get(idx).pass()
				? "text.panorama_capture.route.target.kind.pass"
				: "text.panorama_capture.route.target.kind.capture")));
	}

	public void togglePassNearest(Minecraft client) {
		if (client == null || client.player == null || route.points.isEmpty()) {
			return;
		}
		if (isRouteMutationBlocked(client)) {
			return;
		}
		Vec3 playerPos = currentRouteReferencePos(client);
		int nearestIndex = findNearestPointIndex(playerPos);
		if (nearestIndex < 0) {
			send(client, Component.translatable("text.panorama_capture.route.point.none_nearby"));
			return;
		}

		PanoramaRoutePoint prev = route.points.get(nearestIndex);
		route.points.set(nearestIndex, prev.withPass(!prev.pass()));
		send(client, Component.translatable("text.panorama_capture.route.point.changed",
			nearestIndex + 1,
			Component.translatable(route.points.get(nearestIndex).pass()
				? "text.panorama_capture.route.target.kind.pass"
				: "text.panorama_capture.route.target.kind.capture")));
	}

	public void save(Minecraft client, String fileBaseName) {
		try {
			PanoramaRouteIO.save(route, fileBaseName);
			send(client, Component.translatable("text.panorama_capture.route.file.saved", PanoramaRouteIO.routePath(fileBaseName).toString()));
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to save route", e);
			send(client, Component.translatable("text.panorama_capture.route.file.save_failed", e.getMessage()));
		}
	}

	public void load(Minecraft client, String fileBaseName) {
		if (isRouteMutationBlocked(client)) {
			return;
		}
		try {
			PanoramaRoute loaded = PanoramaRouteIO.load(fileBaseName);
			setRoute(loaded);
			send(client, Component.translatable("text.panorama_capture.route.file.loaded", loaded.points.size()));
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to load route", e);
			send(client, Component.translatable("text.panorama_capture.route.file.load_failed", e.getMessage()));
		}
	}

	public void startRouteCapture(Minecraft client) {
		startRouteCaptureFromIndex(client, 0, "started", null);
	}

	public void startRouteCaptureFromSelection(Minecraft client) {
		int startIndex = selectedRouteIndex();
		startRouteCaptureFromIndex(client, startIndex < 0 ? 0 : startIndex, "started", null);
	}

	public void startRouteCaptureFromNearest(Minecraft client) {
		if (client == null || client.player == null || route.points.isEmpty()) {
			startRouteCapture(client);
			return;
		}

		int nearestIndex = findNearestRouteIndex(new Vec3(client.player.getX(), client.player.getEyeY(), client.player.getZ()));
		if (nearestIndex < 0) {
			nearestIndex = 0;
		}
		startRouteCaptureFromIndex(client, nearestIndex, "resumed", null);
	}

	public boolean hasSavedProgress() {
		try {
			return PanoramaRouteIO.loadCheckpoint(route.name)
				.filter(checkpoint -> checkpoint.matches(route))
				.filter(checkpoint -> checkpoint.nextPointIndex() < route.points.size())
				.isPresent();
		} catch (IOException ignored) {
			return false;
		}
	}

	public void resumeSavedProgress(Minecraft client) {
		try {
			PanoramaRouteCheckpoint checkpoint = PanoramaRouteIO.loadCheckpoint(route.name)
				.filter(saved -> saved.matches(route))
				.orElse(null);
			if (checkpoint == null) {
				send(client, Component.translatable("text.panorama_capture.route.checkpoint.none"));
				return;
			}
			startRouteCaptureFromIndex(client, checkpoint.nextPointIndex(), "resumed", checkpoint.captureRunId());
			if (routeCaptureActive) {
				this.processedRoutePoints = checkpoint.nextPointIndex();
				this.capturedPanoramas = Math.max(0, checkpoint.capturedPanoramas());
				this.passedRoutePoints = Math.max(0, checkpoint.passedRoutePoints());
				saveCheckpoint();
			}
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to load route checkpoint", e);
			send(client, Component.translatable("text.panorama_capture.route.checkpoint.failed", e.getMessage()));
		}
	}

	public void selectPreviousPoint(Minecraft client) {
		if (routeCaptureActive) {
			return;
		}
		moveSelection(client, -1);
	}

	public void selectFirstPoint(Minecraft client) {
		if (routeCaptureActive || route.points.isEmpty()) {
			return;
		}
		routeCaptureIndex = 0;
		announceSelection(client);
	}

	public void selectNextPoint(Minecraft client) {
		if (routeCaptureActive) {
			return;
		}
		moveSelection(client, 1);
	}

	public void selectNearestPoint(Minecraft client) {
		if (routeCaptureActive || client == null || client.player == null || route.points.isEmpty()) {
			return;
		}

		int nearestIndex = findNearestRouteIndex(currentRouteReferencePos(client));
		if (nearestIndex < 0) {
			return;
		}

		routeCaptureIndex = nearestIndex;
		announceSelection(client);
	}

	private void startRouteCaptureFromIndex(Minecraft client, int startIndex, String verb, String existingRunId) {
		if (route.points.isEmpty()) {
			send(client, Component.translatable("text.panorama_capture.route.error.no_points"));
			return;
		}
		if (client == null || client.level == null || client.player == null) {
			return;
		}
		if (PanoramaCaptureClient.CAPTURE.isCapturing()) {
			send(client, Component.translatable("text.panorama_capture.route.error.capture_busy"));
			return;
		}
		String dimension = client.level.dimension().identifier().toString();
		if (!route.dimension.isEmpty() && !route.dimension.equals(dimension)) {
			send(client, Component.translatable("text.panorama_capture.route.error.wrong_dimension", route.dimension, dimension));
			return;
		}
		// Starting capture should stop recording to avoid appending points while capturing.
		this.recording = false;

		int clampedIndex = Mth.clamp(startIndex, 0, Math.max(0, route.points.size() - 1));
		this.routeCaptureActive = true;
		this.routeCaptureIndex = clampedIndex;
		this.routeCaptureRunId = existingRunId == null || existingRunId.isBlank()
			? PanoramaIds.newCaptureRunId()
			: PanoramaIds.sanitizeStableId(existingRunId, "run");
		this.routeCaptureSegmentId = PanoramaIds.newCaptureSegmentId();
		this.routeCaptureSequenceIndex = 0;
		this.processedRoutePoints = clampedIndex;
		this.capturedPanoramas = countCapturePointsBefore(clampedIndex);
		this.passedRoutePoints = countPassPointsBefore(clampedIndex);
		this.pendingCaptureIndex = -1;
		this.pendingOutcomeSequence = 0L;
		this.pendingNodeId = null;
		this.routeCaptureBlocked = false;
		this.routeCaptureError = null;
		setRouteCaptureStatus(PanoramaRouteCapturePhase.MOVING,
			Component.translatable("text.panorama_capture.route.status.starting", clampedIndex + 1, route.points.size()));
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		resetSceneWarmup();
		try {
			PanoramaRouteIO.save(route, route.name);
			saveCheckpoint();
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to persist route before capture", e);
			pauseRouteCaptureWithError(client,
				Component.translatable("text.panorama_capture.route.error.progress_save_failed", e.getMessage()).getString());
			return;
		}
		send(client, Component.translatable("text.panorama_capture.route.started", this.routeCaptureIndex + 1, route.points.size()));
	}

	public void stopRouteCapture(Minecraft client) {
		boolean wasActive = this.routeCaptureActive;
		if (PanoramaCaptureClient.CAPTURE.isCapturing()) {
			PanoramaCaptureClient.CAPTURE.requestCancel();
		}
		this.routeCaptureActive = false;
		this.routeCaptureRunId = null;
		this.routeCaptureSegmentId = null;
		this.routeCaptureSequenceIndex = 0;
		this.pendingCaptureIndex = -1;
		this.pendingNodeId = null;
		this.routeCaptureBlocked = false;
		this.routeCaptureError = null;
		setRouteCaptureStatus(PanoramaRouteCapturePhase.IDLE,
			Component.translatable("text.panorama_capture.route.status.stopped"));
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		resetSceneWarmup();
		stopAutoMove(client);
		if (wasActive) {
			send(client, Component.translatable("text.panorama_capture.route.stopped"));
		}
	}

	public void retryCurrentPoint(Minecraft client) {
		if (!routeCaptureActive || !routeCaptureBlocked || PanoramaCaptureClient.CAPTURE.isCapturing()
			|| PanoramaCaptureClient.CAPTURE.isSettlingAfterCapture() || pendingCaptureIndex >= 0) {
			return;
		}
		try {
			saveCheckpoint();
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to save route checkpoint before retry", e);
			pauseRouteCaptureWithError(client,
				Component.translatable("text.panorama_capture.route.error.progress_save_failed", e.getMessage()).getString());
			return;
		}
		routeCaptureBlocked = false;
		routeCaptureError = null;
		pendingCaptureIndex = -1;
		pendingNodeId = null;
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		resetSceneWarmup();
		setRouteCaptureStatus(PanoramaRouteCapturePhase.MOVING,
			Component.translatable("text.panorama_capture.route.status.retrying", routeCaptureIndex + 1, route.points.size()));
	}

	public void skipCurrentPoint(Minecraft client) {
		if (!routeCaptureActive || PanoramaCaptureClient.CAPTURE.isCapturing()
			|| PanoramaCaptureClient.CAPTURE.isSettlingAfterCapture() || pendingCaptureIndex >= 0
			|| routeCaptureIndex >= route.points.size()) {
			return;
		}
		passedRoutePoints++;
		advanceRoutePoint(client);
		send(client, Component.translatable("text.panorama_capture.route.skipped", processedRoutePoints, route.points.size()));
	}

	public void tick(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return;
		}

		// Recording and capturing should not be active at the same time.
		if (routeCaptureActive) {
			recording = false;
		}

		if (recording) {
			autoAddPoints(client);
		}

		if (routeCaptureActive) {
			tickRouteCapture(client);
		}
	}

	private void autoAddPoints(Minecraft client) {
		if (route.points.isEmpty()) {
			addPointNow(client);
			return;
		}

		PanoramaRoutePoint last = route.points.get(route.points.size() - 1);
		Vec3 playerPos = currentRouteReferencePos(client);
		LocalPlayer player = client.player;
		route.points.addAll(PanoramaRouteSampling.sampleSegment(
			last,
			playerPos.x,
			playerPos.y,
			playerPos.z,
			player.getYRot(),
			player.getXRot(),
			Math.max(1.0, route.spacingBlocks),
			MAX_INTERPOLATED_POINTS_PER_TICK
		));
		if (!route.points.isEmpty()) {
			routeCaptureIndex = route.points.size() - 1;
		}
	}

	private void tickRouteCapture(Minecraft client) {
		if (routeCaptureIndex >= route.points.size()) {
			completeRouteCapture(client);
			return;
		}

		if (PanoramaCaptureClient.CAPTURE.isCapturing()) {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.CAPTURING,
				Component.translatable("text.panorama_capture.route.status.capturing", routeCaptureIndex + 1, route.points.size()));
			stopAutoMove(client);
			return;
		}
		if (PanoramaCaptureClient.CAPTURE.isSettlingAfterCapture()) {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.SETTLING_SHADER,
				Component.translatable(
					"text.panorama_capture.route.status.shader_settle",
					PanoramaCaptureClient.CAPTURE.postCaptureSettleWorldRendersRemaining(),
					PanoramaCaptureClient.CAPTURE.postCaptureSettleRemainingMs() / 1000.0
				));
			stopAutoMove(client);
			throttledStatus(client, routeCaptureStatus);
			return;
		}
		if (pendingCaptureIndex >= 0) {
			handleCompletedCapture(client);
			return;
		}
		if (routeCaptureBlocked) {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.PAUSED_ERROR,
				Component.translatable("text.panorama_capture.route.status.paused_error", routeCaptureIndex + 1, routeCaptureError));
			throttledStatus(client, routeCaptureStatus);
			return;
		}

		PanoramaRoutePoint target = route.points.get(routeCaptureIndex);
		Vec3 targetPos = new Vec3(target.x(), target.y(), target.z());

		if (cameraOnlyModeEnabled) {
			if (target.pass()) {
				passedRoutePoints++;
				advanceRoutePoint(client);
				return;
			}

			if (cameraOnlyWarmupEnabled && !isCenterChunkLoaded(client, targetPos)) {
				long now = System.currentTimeMillis();
				if (cameraWarmupTargetIndex != routeCaptureIndex) {
					cameraWarmupTargetIndex = routeCaptureIndex;
					cameraWarmupStartMs = now;
				}

				long elapsed = now - cameraWarmupStartMs;
				setRouteCaptureStatus(PanoramaRouteCapturePhase.WAITING_CHUNKS,
					Component.translatable("text.panorama_capture.route.status.cached_chunk_missing", routeCaptureIndex + 1));
				throttledStatus(client, routeCaptureStatus);
				if (elapsed >= CAMERA_WARMUP_MAX_MS) {
					cameraWarmupStartMs = now - CAMERA_WARMUP_MIN_MS;
				}
				return;
			}
			resetCameraWarmup();

			ensureSceneWarmupStarted(false);
			if (!isReadyToCaptureAfterSceneWarmup(client, targetPos)) {
				return;
			}
			if (!isReadyToCaptureAfterChunkWait(client, targetPos)) {
				return;
			}
			startPointCapture(client, target, targetPos);
			return;
		}

		Vec3 playerPos = currentRouteReferencePos(client);
		double horizontalArriveRadius = 0.9;
		double verticalArriveRadius = 1.25;
		double dx = playerPos.x - targetPos.x;
		double dy = playerPos.y - targetPos.y;
		double dz = playerPos.z - targetPos.z;
		boolean arrived = (dx * dx + dz * dz) <= (horizontalArriveRadius * horizontalArriveRadius)
			&& Math.abs(dy) <= verticalArriveRadius;
		if (!arrived) {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.MOVING,
				Component.translatable(
					autoMoveEnabled
						? "text.panorama_capture.route.status.teleporting"
						: "text.panorama_capture.route.status.move_manually",
					routeCaptureIndex + 1,
					route.points.size(),
					playerPos.distanceTo(targetPos)
				));
			if (autoMoveEnabled) {
				stopAutoMove(client);
				tryTeleportTowards(client, targetPos);
				if (teleportAttempts >= TELEPORT_MAX_ATTEMPTS
					&& lastTeleportTargetIndex == routeCaptureIndex
					&& System.currentTimeMillis() - lastTeleportMs >= TELEPORT_RETRY_INTERVAL_MS) {
					pauseRouteCaptureWithError(client,
						Component.translatable("text.panorama_capture.route.error.teleport_failed", TELEPORT_MAX_ATTEMPTS).getString());
					return;
				}
			}
			throttledStatus(client, routeCaptureStatus);
			return;
		}

		stopAutoMove(client);

		if (target.pass()) {
			passedRoutePoints++;
			advanceRoutePoint(client);
			return;
		}

		ensureSceneWarmupStarted(lastTeleportTargetIndex == routeCaptureIndex);
		if (!isReadyToCaptureAfterSceneWarmup(client, targetPos)) {
			return;
		}

		if (!isReadyToCaptureAfterChunkWait(client, targetPos)) {
			return;
		}

		client.player.setYRot(target.yaw());
		client.player.setXRot(target.pitch());
		client.player.yRotO = target.yaw();
		client.player.xRotO = target.pitch();

		startPointCapture(client, target, targetPos);
	}

	private void startPointCapture(Minecraft client, PanoramaRoutePoint target, Vec3 targetPos) {
		Vec3 cameraPos = cameraPosForPoint(targetPos);
		long beforeSequence = PanoramaCaptureClient.CAPTURE.lastOutcome().sequence();
		boolean started = PanoramaCaptureClient.CAPTURE.startCaptureAt(
			cameraPos,
			target.yaw(),
			target.pitch(),
			buildRouteCaptureContext(target, routeCaptureIndex, cameraPos)
		);
		if (!started) {
			pauseRouteCaptureWithError(client, Component.translatable("text.panorama_capture.route.error.start_failed").getString());
			return;
		}
		pendingCaptureIndex = routeCaptureIndex;
		pendingOutcomeSequence = beforeSequence;
		pendingNodeId = target.id();
		setRouteCaptureStatus(PanoramaRouteCapturePhase.CAPTURING,
			Component.translatable("text.panorama_capture.route.status.capturing", routeCaptureIndex + 1, route.points.size()));
	}

	private void handleCompletedCapture(Minecraft client) {
		PanoramaCaptureOutcome outcome = PanoramaCaptureClient.CAPTURE.lastOutcome();
		if (outcome.sequence() <= pendingOutcomeSequence) {
			pauseRouteCaptureWithError(client, Component.translatable("text.panorama_capture.route.error.no_result").getString());
			return;
		}
		if (!outcome.success() || !Objects.equals(pendingNodeId, outcome.nodeId())) {
			String detail = outcome.message() == null ? "Unknown capture failure" : outcome.message();
			pauseRouteCaptureWithError(client, detail);
			return;
		}

		capturedPanoramas++;
		routeCaptureSequenceIndex++;
		pendingCaptureIndex = -1;
		pendingOutcomeSequence = outcome.sequence();
		pendingNodeId = null;
		advanceRoutePoint(client);
	}

	private void advanceRoutePoint(Minecraft client) {
		processedRoutePoints = Math.max(processedRoutePoints + 1, routeCaptureIndex + 1);
		routeCaptureIndex++;
		pendingCaptureIndex = -1;
		pendingNodeId = null;
		routeCaptureBlocked = false;
		routeCaptureError = null;
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		resetSceneWarmup();
		try {
			saveCheckpoint();
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to update route checkpoint", e);
			pauseRouteCaptureWithError(client,
				Component.translatable("text.panorama_capture.route.error.progress_save_failed", e.getMessage()).getString());
			return;
		}
		if (routeCaptureIndex >= route.points.size()) {
			completeRouteCapture(client);
		} else {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.MOVING,
				Component.translatable("text.panorama_capture.route.status.next", routeCaptureIndex + 1, route.points.size()));
		}
	}

	private void pauseRouteCaptureWithError(Minecraft client, String detail) {
		routeCaptureBlocked = true;
		routeCaptureError = detail == null || detail.isBlank() ? "Unknown error" : detail;
		pendingCaptureIndex = -1;
		pendingNodeId = null;
		setRouteCaptureStatus(PanoramaRouteCapturePhase.PAUSED_ERROR,
			Component.translatable("text.panorama_capture.route.status.paused_error", routeCaptureIndex + 1, routeCaptureError));
		send(client, routeCaptureStatus);
	}

	private void completeRouteCapture(Minecraft client) {
		routeCaptureActive = false;
		routeCaptureRunId = null;
		routeCaptureSegmentId = null;
		routeCaptureSequenceIndex = 0;
		pendingCaptureIndex = -1;
		pendingNodeId = null;
		routeCaptureBlocked = false;
		routeCaptureError = null;
		resetChunkWait();
		resetTeleport();
		resetCameraWarmup();
		resetSceneWarmup();
		stopAutoMove(client);
		setRouteCaptureStatus(PanoramaRouteCapturePhase.FINISHED,
			Component.translatable("text.panorama_capture.route.status.finished", capturedPanoramas, passedRoutePoints));
		try {
			PanoramaRouteIO.deleteCheckpoint(route.name);
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to delete completed route checkpoint", e);
		}
		send(client, routeCaptureStatus);
	}

	private void setRouteCaptureStatus(PanoramaRouteCapturePhase phase, Component status) {
		this.routeCapturePhase = Objects.requireNonNullElse(phase, PanoramaRouteCapturePhase.IDLE);
		this.routeCaptureStatus = Objects.requireNonNullElseGet(status,
			() -> Component.translatable("text.panorama_capture.route.status.idle"));
	}

	private void resetCaptureProgress(PanoramaRouteCapturePhase phase, Component status) {
		this.processedRoutePoints = 0;
		this.capturedPanoramas = 0;
		this.passedRoutePoints = 0;
		this.pendingCaptureIndex = -1;
		this.pendingOutcomeSequence = 0L;
		this.pendingNodeId = null;
		this.routeCaptureBlocked = false;
		this.routeCaptureError = null;
		setRouteCaptureStatus(phase, status);
	}

	private int countCapturePointsBefore(int exclusiveEnd) {
		int count = 0;
		int end = Mth.clamp(exclusiveEnd, 0, route.points.size());
		for (int i = 0; i < end; i++) {
			if (!route.points.get(i).pass()) {
				count++;
			}
		}
		return count;
	}

	private int countPassPointsBefore(int exclusiveEnd) {
		int count = 0;
		int end = Mth.clamp(exclusiveEnd, 0, route.points.size());
		for (int i = 0; i < end; i++) {
			if (route.points.get(i).pass()) {
				count++;
			}
		}
		return count;
	}

	private void saveCheckpoint() throws IOException {
		if (routeCaptureRunId == null || routeCaptureRunId.isBlank()) {
			return;
		}
		PanoramaRouteIO.saveCheckpoint(new PanoramaRouteCheckpoint(
			route.name,
			route.dimension,
			route.createdAtEpochMs,
			route.points.size(),
			PanoramaRouteCheckpoint.fingerprint(route),
			Mth.clamp(routeCaptureIndex, 0, route.points.size()),
			capturedPanoramas,
			passedRoutePoints,
			routeCaptureRunId,
			System.currentTimeMillis()
		));
	}

	private void tryTeleportTowards(Minecraft client, Vec3 targetPos) {
		if (client == null || client.player == null) {
			return;
		}

		long now = System.currentTimeMillis();
		if (lastTeleportTargetIndex != routeCaptureIndex) {
			lastTeleportTargetIndex = routeCaptureIndex;
			lastTeleportMs = 0L;
			teleportAttempts = 0;
		}
		if (teleportAttempts >= TELEPORT_MAX_ATTEMPTS
			|| (lastTeleportMs > 0L && (now - lastTeleportMs) < TELEPORT_RETRY_INTERVAL_MS)) {
			return;
		}

		Vec3 playerPos = currentRouteReferencePos(client);
		double dist = playerPos.distanceTo(targetPos);
		if (dist < TELEPORT_MIN_DISTANCE_BLOCKS) {
			return;
		}

		lastTeleportMs = now;
		teleportAttempts++;

		// Teleport commands use feet coordinates while format v2 route points store camera-eye coordinates.
		double feetY = route.formatVersion >= 2 ? targetPos.y - CAMERA_EYE_OFFSET_BLOCKS : targetPos.y;
		Vec3 teleportPos = new Vec3(targetPos.x, feetY + 0.05, targetPos.z);

		// Multiplayer: request teleport via command (server-side). Singleplayer: move locally.
		if (client.isLocalServer()) {
			try {
				client.player.snapTo(teleportPos.x, teleportPos.y, teleportPos.z);
				beginSceneWarmup(true);
				return;
			} catch (Throwable ignored) {
				// fall through
			}
			try {
				client.player.setPos(teleportPos.x, teleportPos.y, teleportPos.z);
				beginSceneWarmup(true);
			} catch (Throwable ignored) {
			}
			return;
		}

		// Prefer "tppos" (as requested). If your server uses "tp", change this string.
		String cmd = String.format(java.util.Locale.ROOT, "tppos %.3f %.3f %.3f", teleportPos.x, teleportPos.y, teleportPos.z);
		try {
			client.player.connection.sendCommand(cmd);
			beginSceneWarmup(true);
		} catch (Throwable ignored) {
			try {
				client.player.connection.sendChat("/" + cmd);
				beginSceneWarmup(true);
			} catch (Throwable ignored2) {
			}
		}
	}

	private void stopAutoMove(Minecraft client) {
		// Automatic movement uses a bounded teleport request and never captures user movement keys.
	}

	private void moveSelection(Minecraft client, int delta) {
		if (route.points.isEmpty()) {
			return;
		}
		int current = selectedRouteIndex();
		if (current < 0) {
			current = 0;
		}
		routeCaptureIndex = Mth.clamp(current + delta, 0, route.points.size() - 1);
		announceSelection(client);
	}

	private void announceSelection(Minecraft client) {
		sendActionbar(client, selectedRouteStatusText());
	}

	private boolean isRouteMutationBlocked(Minecraft client) {
		if (!routeCaptureActive) {
			return false;
		}
		sendActionbar(client, Component.translatable("text.panorama_capture.route.error.edit_while_capturing"));
		return true;
	}

	private void throttledStatus(Minecraft client, Component message) {
		long now = System.currentTimeMillis();
		if (now - lastStatusMessageMs < 750L) {
			return;
		}
		lastStatusMessageMs = now;
		sendActionbar(client, message);
	}

	private static void send(Minecraft client, Component message) {
		if (client == null || client.player == null) {
			return;
		}
		client.player.sendSystemMessage(message);
	}

	private static void sendActionbar(Minecraft client, Component message) {
		if (client == null || client.player == null) {
			return;
		}
		client.player.sendOverlayMessage(message);
	}

	private boolean isReadyToCaptureAfterChunkWait(Minecraft client, Vec3 targetPos) {
		if (!chunkWaitEnabled) {
			return true;
		}

		long now = System.currentTimeMillis();
		if (chunkWaitTargetIndex != routeCaptureIndex) {
			chunkWaitTargetIndex = routeCaptureIndex;
			chunkWaitStartMs = now;
			chunkWaitLastCheckMs = 0L;
			chunkWaitStableChecks = 0;
			chunkWaitLastMissing = 0;
			chunkWaitLastTotal = 0;

			chunkWaitClientViewDistance = getClientViewDistance(client);
			chunkWaitServerRadius = getServerChunkMapRadius(client);

			int effective = Math.min(chunkWaitClientViewDistance, chunkWaitRequestedRadius);
			if (chunkWaitServerRadius > 0) {
				effective = Math.min(effective, chunkWaitServerRadius);
			}
			chunkWaitRadius = Mth.clamp(effective, 2, Math.min(16, CHUNK_WAIT_MAX_RADIUS));
		}
		setRouteCaptureStatus(PanoramaRouteCapturePhase.WAITING_CHUNKS, chunkWaitMessage(now, false));

		if (now - chunkWaitLastCheckMs < CHUNK_WAIT_CHECK_INTERVAL_MS) {
			throttledStatus(client, chunkWaitMessage(now, false));
			return false;
		}
		chunkWaitLastCheckMs = now;

		ChunkLoadProgress progress = checkChunkCoverageLoaded(client, targetPos, chunkWaitRadius);
		chunkWaitLastMissing = progress.missing();
		chunkWaitLastTotal = progress.total();

		boolean loaded = progress.missing() == 0;
		if (loaded) {
			chunkWaitStableChecks++;
		} else {
			chunkWaitStableChecks = 0;
		}

		long elapsed = now - chunkWaitStartMs;
		boolean timedOut = elapsed >= CHUNK_WAIT_TIMEOUT_MS;

		if (chunkWaitStableChecks < CHUNK_WAIT_STABLE_CHECKS_REQUIRED) {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.WAITING_CHUNKS, chunkWaitMessage(now, timedOut));
			throttledStatus(client, chunkWaitMessage(now, timedOut));
			return false;
		}
		return true;
	}

	private Component chunkWaitMessage(long now, boolean timedOut) {
		int loaded = Math.max(0, chunkWaitLastTotal - chunkWaitLastMissing);
		int total = Math.max(1, chunkWaitLastTotal);

		long elapsed = Math.max(0L, now - chunkWaitStartMs);
		long remain = Math.max(0L, CHUNK_WAIT_TIMEOUT_MS - elapsed);
		if (timedOut) {
			return Component.translatable("text.panorama_capture.route.status.chunk_wait_long", loaded, total, chunkWaitRadius);
		}
		return Component.translatable("text.panorama_capture.route.status.chunk_wait", loaded, total, chunkWaitRadius, remain / 1000.0);
	}

	private void resetChunkWait() {
		chunkWaitTargetIndex = -1;
		chunkWaitStartMs = 0L;
		chunkWaitLastCheckMs = 0L;
		chunkWaitRadius = -1;
		chunkWaitStableChecks = 0;
		chunkWaitLastMissing = 0;
		chunkWaitLastTotal = 0;
		chunkWaitClientViewDistance = 0;
		chunkWaitServerRadius = 0;
	}

	private void resetTeleport() {
		lastTeleportTargetIndex = -1;
		lastTeleportMs = 0L;
		teleportAttempts = 0;
	}

	private void resetCameraWarmup() {
		cameraWarmupTargetIndex = -1;
		cameraWarmupStartMs = 0L;
	}

	private void ensureSceneWarmupStarted(boolean triggeredByTeleport) {
		if (sceneWarmupCompletedTargetIndex == routeCaptureIndex) {
			return;
		}
		if (sceneWarmupTargetIndex == routeCaptureIndex) {
			sceneWarmupTriggeredByTeleport |= triggeredByTeleport;
			return;
		}
		beginSceneWarmup(triggeredByTeleport);
	}

	private void beginSceneWarmup(boolean triggeredByTeleport) {
		sceneWarmupTargetIndex = routeCaptureIndex;
		sceneWarmupStartMs = 0L;
		sceneWarmupLastCheckMs = 0L;
		sceneWarmupStableChecks = 0;
		sceneWarmupRadius = -1;
		sceneWarmupLastMissing = 0;
		sceneWarmupLastTotal = 0;
		sceneWarmupTriggeredByTeleport = triggeredByTeleport;
		sceneGeometryInvalidated = false;
		sceneWarmupLastPlayerX = Double.NaN;
		sceneWarmupLastPlayerY = Double.NaN;
		sceneWarmupLastPlayerZ = Double.NaN;
	}

	private void resetSceneWarmup() {
		sceneWarmupTargetIndex = -1;
		sceneWarmupCompletedTargetIndex = -1;
		sceneWarmupStartMs = 0L;
		sceneWarmupLastCheckMs = 0L;
		sceneWarmupStableChecks = 0;
		sceneWarmupRadius = -1;
		sceneWarmupLastMissing = 0;
		sceneWarmupLastTotal = 0;
		sceneWarmupTriggeredByTeleport = false;
		sceneGeometryInvalidated = false;
		sceneWarmupLastPlayerX = Double.NaN;
		sceneWarmupLastPlayerY = Double.NaN;
		sceneWarmupLastPlayerZ = Double.NaN;
	}

	private boolean isReadyToCaptureAfterSceneWarmup(Minecraft client, Vec3 targetPos) {
		if (sceneWarmupCompletedTargetIndex == routeCaptureIndex) {
			return true;
		}
		if (sceneWarmupTargetIndex != routeCaptureIndex) {
			return true;
		}

		long now = System.currentTimeMillis();
		if (sceneWarmupStartMs == 0L) {
			sceneWarmupStartMs = now;
			sceneWarmupRadius = determineSceneWarmupRadius(client);
		}
		setRouteCaptureStatus(PanoramaRouteCapturePhase.WAITING_SCENE, sceneWarmupMessage(now, false));
		if (now - sceneWarmupLastCheckMs < SCENE_WARMUP_CHECK_INTERVAL_MS) {
			throttledStatus(client, sceneWarmupMessage(now, false));
			return false;
		}
		sceneWarmupLastCheckMs = now;

		if (!sceneGeometryInvalidated) {
			try {
				client.levelRenderer.invalidateCompiledGeometry(
					client.level, client.options, client.gameRenderer.mainCamera(), client.getBlockColors());
			} catch (Throwable ignored) {
			}
			sceneGeometryInvalidated = true;
		}

		ChunkLoadProgress progress = checkChunkAreaLoaded(client, targetPos, sceneWarmupRadius);
		sceneWarmupLastMissing = progress.missing();
		sceneWarmupLastTotal = progress.total();

		Vec3 playerPos = currentRouteReferencePos(client);
		boolean positionStable = hasStableScenePosition(playerPos);
		recordScenePosition(playerPos);

		boolean loaded = progress.missing() == 0;
		boolean rendererReady = client.levelRenderer.hasRenderedAllSections();
		if (loaded && positionStable && rendererReady) {
			sceneWarmupStableChecks++;
		} else {
			sceneWarmupStableChecks = 0;
		}

		long elapsed = now - sceneWarmupStartMs;
		boolean timedOut = elapsed >= SCENE_WARMUP_TIMEOUT_MS;
		if (sceneWarmupStableChecks < SCENE_WARMUP_STABLE_CHECKS_REQUIRED) {
			setRouteCaptureStatus(PanoramaRouteCapturePhase.WAITING_SCENE, sceneWarmupMessage(now, timedOut));
			throttledStatus(client, sceneWarmupMessage(now, timedOut));
			return false;
		}

		sceneWarmupCompletedTargetIndex = routeCaptureIndex;
		sceneWarmupTargetIndex = -1;
		return true;
	}

	private boolean hasStableScenePosition(Vec3 playerPos) {
		if (Double.isNaN(sceneWarmupLastPlayerX)) {
			return false;
		}
		double dx = playerPos.x - sceneWarmupLastPlayerX;
		double dy = playerPos.y - sceneWarmupLastPlayerY;
		double dz = playerPos.z - sceneWarmupLastPlayerZ;
		double epsilonSq = SCENE_WARMUP_POSITION_EPSILON * SCENE_WARMUP_POSITION_EPSILON;
		return (dx * dx + dy * dy + dz * dz) <= epsilonSq;
	}

	private void recordScenePosition(Vec3 playerPos) {
		sceneWarmupLastPlayerX = playerPos.x;
		sceneWarmupLastPlayerY = playerPos.y;
		sceneWarmupLastPlayerZ = playerPos.z;
	}

	private int determineSceneWarmupRadius(Minecraft client) {
		int effective = getClientViewDistance(client);
		int serverRadius = getServerChunkMapRadius(client);
		if (serverRadius > 0) {
			effective = Math.min(effective, serverRadius);
		}
		return Mth.clamp(Math.min(effective, 2), 1, SCENE_WARMUP_MAX_RADIUS);
	}

	private Component sceneWarmupMessage(long now, boolean timedOut) {
		int loaded = Math.max(0, sceneWarmupLastTotal - sceneWarmupLastMissing);
		int total = Math.max(1, sceneWarmupLastTotal);
		if (timedOut) {
			return Component.translatable(
				"text.panorama_capture.route.status.scene_wait_long",
				loaded, total, sceneWarmupStableChecks, SCENE_WARMUP_STABLE_CHECKS_REQUIRED);
		}

		long elapsed = Math.max(0L, now - sceneWarmupStartMs);
		long remain = Math.max(0L, SCENE_WARMUP_TIMEOUT_MS - elapsed);
		return Component.translatable(
			sceneWarmupTriggeredByTeleport
				? "text.panorama_capture.route.status.scene_wait_teleport"
				: "text.panorama_capture.route.status.scene_wait",
			loaded, total, sceneWarmupStableChecks, SCENE_WARMUP_STABLE_CHECKS_REQUIRED, remain / 1000.0);
	}

	private static boolean isCenterChunkLoaded(Minecraft client, Vec3 pos) {
		ChunkPos centerChunk = new ChunkPos(Mth.floor(pos.x) >> 4, Mth.floor(pos.z) >> 4);
		return isChunkLoaded(client, centerChunk.x(), centerChunk.z());
	}

	private Vec3 cameraPosForPoint(Vec3 pointPos) {
		// New routes store eye coordinates; legacy routes store feet coordinates.
		if (route != null && route.formatVersion >= 2) {
			return pointPos;
		}
		return new Vec3(pointPos.x, pointPos.y + CAMERA_EYE_OFFSET_BLOCKS, pointPos.z);
	}

	private Vec3 currentRouteReferencePos(Minecraft client) {
		if (client == null || client.player == null) {
			return Vec3.ZERO;
		}
		if (route != null && route.formatVersion >= 2) {
			return new Vec3(client.player.getX(), client.player.getEyeY(), client.player.getZ());
		}
		return new Vec3(client.player.getX(), client.player.getY(), client.player.getZ());
	}

	private PanoramaCaptureContext buildRouteCaptureContext(PanoramaRoutePoint point, int pointIndex, Vec3 cameraPos) {
		String previousNodeId = findAdjacentNodeId(pointIndex, -1);
		String nextNodeId = findAdjacentNodeId(pointIndex, 1);
		double routeDistanceFromStart = routeDistance(0, pointIndex);
		double routeTotalDistance = routeDistance(0, Math.max(0, route.points.size() - 1));
		boolean sceneReady = sceneWarmupCompletedTargetIndex == pointIndex
			&& sceneWarmupStableChecks >= SCENE_WARMUP_STABLE_CHECKS_REQUIRED;
		boolean chunksReady = chunkWaitEnabled
			&& chunkWaitTargetIndex == pointIndex
			&& chunkWaitStableChecks >= CHUNK_WAIT_STABLE_CHECKS_REQUIRED
			&& chunkWaitLastMissing == 0;
		PanoramaCaptureQuality quality = new PanoramaCaptureQuality(
			sceneReady ? "ready" : "not_checked",
			chunksReady ? "ready" : "not_checked",
			sceneWarmupStableChecks,
			sceneWarmupRadius < 0 ? null : sceneWarmupRadius,
			sceneWarmupLastTotal <= 0 ? null : sceneWarmupLastMissing,
			sceneWarmupLastTotal <= 0 ? null : sceneWarmupLastTotal,
			chunkWaitStableChecks,
			chunkWaitRadius < 0 ? null : chunkWaitRadius,
			chunkWaitLastTotal <= 0 ? null : chunkWaitLastMissing,
			chunkWaitLastTotal <= 0 ? null : chunkWaitLastTotal,
			chunksReady,
			lastTeleportTargetIndex == pointIndex,
			cameraOnlyModeEnabled
		);
		return PanoramaCaptureContext.route(
			routeCaptureRunId == null ? PanoramaIds.newCaptureRunId() : routeCaptureRunId,
			routeCaptureSegmentId == null ? PanoramaIds.newCaptureSegmentId() : routeCaptureSegmentId,
			routeCaptureSequenceIndex,
			point.id(),
			route.name,
			pointIndex + 1,
			route.points.size(),
			previousNodeId,
			nextNodeId,
			PanoramaRouteCheckpoint.fingerprint(route),
			routeDistanceFromStart,
			routeTotalDistance,
			cameraPos.x,
			cameraPos.y,
			cameraPos.z,
			quality
		);
	}

	private double routeDistance(int startIndex, int endIndex) {
		if (route.points.size() < 2 || endIndex <= startIndex) {
			return 0.0;
		}
		int from = Mth.clamp(startIndex, 0, route.points.size() - 1);
		int to = Mth.clamp(endIndex, from, route.points.size() - 1);
		double distance = 0.0;
		for (int i = from + 1; i <= to; i++) {
			PanoramaRoutePoint previous = route.points.get(i - 1);
			PanoramaRoutePoint current = route.points.get(i);
			double dx = current.x() - previous.x();
			double dy = current.y() - previous.y();
			double dz = current.z() - previous.z();
			distance += Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
		return distance;
	}

	private record ChunkLoadProgress(int missing, int total) {
	}

	private static ChunkLoadProgress checkChunkCoverageLoaded(Minecraft client, Vec3 centerPos, int radius) {
		ChunkPos centerChunk = new ChunkPos(Mth.floor(centerPos.x) >> 4, Mth.floor(centerPos.z) >> 4);
		var offsets = PanoramaChunkCoverage.sampleOffsets(radius);
		int missing = 0;
		for (PanoramaChunkCoverage.ChunkOffset offset : offsets) {
			int cx = centerChunk.x() + offset.x();
			int cz = centerChunk.z() + offset.z();
			if (!isChunkLoaded(client, cx, cz)) {
				missing++;
			}
		}
		return new ChunkLoadProgress(missing, offsets.size());
	}

	private static ChunkLoadProgress checkChunkAreaLoaded(Minecraft client, Vec3 centerPos, int radius) {
		int r = Math.max(0, radius);
		ChunkPos centerChunk = new ChunkPos(Mth.floor(centerPos.x) >> 4, Mth.floor(centerPos.z) >> 4);

		int total = 0;
		int missing = 0;
		for (int dz = -r; dz <= r; dz++) {
			for (int dx = -r; dx <= r; dx++) {
				total++;
				int cx = centerChunk.x() + dx;
				int cz = centerChunk.z() + dz;
				if (!isChunkLoaded(client, cx, cz)) {
					missing++;
				}
			}
		}

		return new ChunkLoadProgress(missing, total);
	}

	private int findNearestPointIndex(Vec3 playerPos) {
		int nearestIndex = -1;
		double nearestDistSq = Double.MAX_VALUE;
		for (int i = 0; i < route.points.size(); i++) {
			PanoramaRoutePoint point = route.points.get(i);
			double dx = playerPos.x - point.x();
			double dy = playerPos.y - point.y();
			double dz = playerPos.z - point.z();
			double distSq = dx * dx + dy * dy + dz * dz;
			if (distSq < nearestDistSq) {
				nearestDistSq = distSq;
				nearestIndex = i;
			}
		}

		if (nearestIndex < 0) {
			return -1;
		}
		if (nearestDistSq > NEARBY_POINT_TOGGLE_RADIUS * NEARBY_POINT_TOGGLE_RADIUS) {
			return -1;
		}
		return nearestIndex;
	}

	private int findNearestRouteIndex(Vec3 playerPos) {
		int nearestIndex = -1;
		double nearestDistSq = Double.MAX_VALUE;
		for (int i = 0; i < route.points.size(); i++) {
			PanoramaRoutePoint point = route.points.get(i);
			double dx = playerPos.x - point.x();
			double dy = playerPos.y - point.y();
			double dz = playerPos.z - point.z();
			double distSq = dx * dx + dy * dy + dz * dz;
			if (distSq < nearestDistSq) {
				nearestDistSq = distSq;
				nearestIndex = i;
			}
		}
		return nearestIndex;
	}

	private String findAdjacentNodeId(int pointIndex, int step) {
		for (int i = pointIndex + step; i >= 0 && i < route.points.size(); i += step) {
			PanoramaRoutePoint point = route.points.get(i);
			if (!point.pass()) {
				return point.id();
			}
		}
		return null;
	}

	private static int getClientViewDistance(Minecraft client) {
		if (client == null || client.options == null) {
			return 8;
		}

		try {
			return Mth.clamp(client.options.getEffectiveRenderDistance(), 2, CHUNK_WAIT_MAX_RADIUS);
		} catch (Throwable ignored) {
		}

		try {
			return Mth.clamp(client.options.renderDistance().get(), 2, CHUNK_WAIT_MAX_RADIUS);
		} catch (Throwable ignored) {
		}

		return 8;
	}

	private static boolean isChunkLoaded(Minecraft client, int chunkX, int chunkZ) {
		if (client == null || client.level == null) {
			return false;
		}

		try {
			return client.level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) != null;
		} catch (NoSuchMethodError ignored) {
			// Fall through to reflective probing (signature-based, no name assumptions).
		} catch (Throwable t) {
			return false;
		}

		Object chunkManager = getChunkManagerObject(client);
		if (chunkManager == null) {
			return false;
		}

		Method best = null;
		for (Method m : chunkManager.getClass().getMethods()) {
			Class<?>[] params = m.getParameterTypes();
			if (params.length != 4) {
				continue;
			}
			if (params[0] != int.class || params[1] != int.class || params[3] != boolean.class) {
				continue;
			}
			if (!ChunkStatus.class.isAssignableFrom(params[2])) {
				continue;
			}
			best = m;
			break;
		}

		if (best == null) {
			return false;
		}

		try {
			Object chunk = best.invoke(chunkManager, chunkX, chunkZ, ChunkStatus.FULL, false);
			return chunk != null;
		} catch (ReflectiveOperationException ignored) {
			return false;
		}
	}

	private static int getServerChunkMapRadius(Minecraft client) {
		if (client == null || client.level == null) {
			return -1;
		}

		Object chunkManager = getChunkManagerObject(client);
		if (chunkManager == null) {
			return -1;
		}

		Object chunkMap = null;
		for (Field f : chunkManager.getClass().getDeclaredFields()) {
			Class<?> type = f.getType();
			if (type.isPrimitive()) {
				continue;
			}
			if (!looksLikeClientChunkMap(type)) {
				continue;
			}
			try {
				f.setAccessible(true);
				chunkMap = f.get(chunkManager);
				break;
			} catch (IllegalAccessException ignored) {
			}
		}
		if (chunkMap == null) {
			return -1;
		}

		Integer radius = null;
		Integer fallbackSmallFinal = null;

		// Second pass: collect all final int values and match diameter == 2*radius + 1.
		int[] finals = new int[0];
		int count = 0;
		for (Field f : chunkMap.getClass().getDeclaredFields()) {
			if (f.getType() != int.class || !Modifier.isFinal(f.getModifiers())) {
				continue;
			}
			try {
				f.setAccessible(true);
				int value = f.getInt(chunkMap);
				if (value <= 0 || value > CHUNK_WAIT_MAX_RADIUS * 4) {
					continue;
				}
				if (fallbackSmallFinal == null || value < fallbackSmallFinal) {
					fallbackSmallFinal = value;
				}
				if (count == finals.length) {
					int[] next = new int[Math.max(4, finals.length * 2)];
					System.arraycopy(finals, 0, next, 0, finals.length);
					finals = next;
				}
				finals[count++] = value;
			} catch (IllegalAccessException ignored) {
			}
		}
		for (int i = 0; i < count; i++) {
			for (int j = 0; j < count; j++) {
				if (i == j) {
					continue;
				}
				int a = finals[i];
				int b = finals[j];
				if (b == (2 * a + 1)) {
					radius = a;
					break;
				}
			}
			if (radius != null) {
				break;
			}
		}

		if (radius != null) {
			return Mth.clamp(radius, 2, CHUNK_WAIT_MAX_RADIUS);
		}
		if (fallbackSmallFinal != null) {
			return Mth.clamp(fallbackSmallFinal, 2, CHUNK_WAIT_MAX_RADIUS);
		}
		return -1;
	}

	private static Object getChunkManagerObject(Minecraft client) {
		if (client == null || client.level == null) {
			return null;
		}

		try {
			return client.level.getChunkSource();
		} catch (Throwable ignored) {
		}

		Object world = client.level;
		for (Method m : world.getClass().getMethods()) {
			if (m.getParameterCount() != 0) {
				continue;
			}
			if (!ChunkSource.class.isAssignableFrom(m.getReturnType())) {
				continue;
			}
			try {
				return m.invoke(world);
			} catch (ReflectiveOperationException ignored) {
			}
		}

		return null;
	}

	private static boolean looksLikeClientChunkMap(Class<?> type) {
		int finalIntCount = 0;
		boolean hasAtomicReferenceArray = false;

		for (Field f : type.getDeclaredFields()) {
			Class<?> ft = f.getType();
			if (ft == int.class && Modifier.isFinal(f.getModifiers())) {
				finalIntCount++;
			}
			if (java.util.concurrent.atomic.AtomicReferenceArray.class.isAssignableFrom(ft)) {
				hasAtomicReferenceArray = true;
			}
		}

		// ClientChunkManager$ClientChunkMap has an AtomicReferenceArray of chunks and a couple of final ints (radius/diameter).
		return hasAtomicReferenceArray && finalIntCount >= 2;
	}

	private void persistRouteOptions() {
		PanoramaConfig config = new PanoramaConfig(PanoramaCaptureClient.CONFIG.get());
		config.routeAutoTeleport = autoMoveEnabled;
		config.routeWaitForChunks = chunkWaitEnabled;
		config.routeCameraOnly = cameraOnlyModeEnabled;
		config.routeCameraWarmup = cameraOnlyWarmupEnabled;
		config.routeChunkRadius = chunkWaitRequestedRadius;
		PanoramaCaptureClient.CONFIG.set(config);
		PanoramaCaptureClient.CONFIG.save();
	}
}
