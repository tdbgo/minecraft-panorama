package kr.playcity.panorama.capture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.config.PanoramaConfig;
import kr.playcity.panorama.metadata.PanoramaMetadata;
import kr.playcity.panorama.mixin.GameRendererAccessor;
import kr.playcity.panorama.ui.PanoramaCaptureOverlayScreen;
import kr.playcity.panorama.util.FabricLoaderCompat;
import kr.playcity.panorama.util.PanoramaIds;
import kr.playcity.panorama.util.PanoramaPaths;
import kr.playcity.panorama.util.PanoramaTime;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.Vec3;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class PanoramaCaptureManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final DateTimeFormatter FILE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
	private static final int INITIAL_PANORAMA_PREWARM_PASSES = 1;
	private static final PanoramaCubemapFace[] CUBEMAP_FACES = PanoramaCubemapFace.values();
	private static final int CUBEMAP_FACE_COUNT = CUBEMAP_FACES.length;

	private enum Stage {
		IDLE,
		PREPARING,
		RENDERING,
		CONVERTING,
		SAVING
	}

	private volatile Stage stage = Stage.IDLE;
	private volatile boolean cancelRequested = false;
	private volatile boolean screenshotPending = false;
	private volatile boolean awaitingWorldRender = false;
	private int sessionId = 0;

	private Screen previousScreen;
	private boolean previousHudHidden;
	private boolean clientStateCaptured;
	private boolean captureRenderStateApplied;
	private boolean previousBlockOutlineEnabled;
	private boolean previousCameraPanoramicMode;
	private boolean cameraPanoramicModeCaptured;

	private Entity previousCameraEntity;
	private Marker virtualCameraEntity;
	private Object virtualCameraWorldRef;
	private boolean useVirtualCamera;
	private double virtualCameraX;
	private double virtualCameraY;
	private double virtualCameraZ;

	private Integer previousFov;
	private Boolean previousBobView;
	private Double previousFovEffectsScale;
	private CameraType previousPerspective;

	private int previousWindowFramebufferWidth;
	private int previousWindowFramebufferHeight;
	private int previousFramebufferWidth;
	private int previousFramebufferHeight;

	private float previousPlayerYaw;
	private float previousPlayerPitch;
	private float previousPlayerLastYaw;
	private float previousPlayerLastPitch;

	private PanoramaConfig config;
	private float captureYaw;
	private float capturePitch;
	private float renderPitch;
	private int coverage;
	private String timestamp;
	private String worldName;
	private String dimensionId;
	private String capturedAt;
	private String panoId;
	private int posX;
	private int posY;
	private int posZ;
	private double posFx;
	private double posFy;
	private double posFz;
	private String ptime;
	private PanoramaCaptureContext captureContext;

	private volatile int faceIndex = 0;
	private NativeImage[] faces;
	private NativeImage outputImage;
	private int warmupWorldRendersRemaining = 0;
	private int perFaceWarmupWorldRendersRemaining = 0;
	private int panoramaPrewarmPassesRemaining = 0;
	private int panoramaPrewarmFaceIndex = 0;
	private Entity scheduledCameraEntity;
	private PanoramaCubemapFace scheduledFace;

	private volatile Component overlayLine1;
	private volatile Component overlayLine2;
	private long postCaptureSettleMinMs = 0L;
	private int postCaptureSettleWorldRendersTarget = 0;
	private long postCaptureSettleStartMs = 0L;
	private int postCaptureSettleWorldRendersRemaining = 0;
	private volatile PanoramaCaptureOutcome lastOutcome = PanoramaCaptureOutcome.none();
	private long outcomeSequence = 0L;
	private boolean currentCaptureSaved;
	private boolean currentCaptureCancelled;
	private String currentCaptureFailure;

	public boolean isCapturing() {
		return stage != Stage.IDLE;
	}

	public boolean isSettlingAfterCapture() {
		if (postCaptureSettleStartMs == 0L) {
			return false;
		}
		long elapsed = Math.max(0L, System.currentTimeMillis() - postCaptureSettleStartMs);
		return elapsed < postCaptureSettleMinMs || postCaptureSettleWorldRendersRemaining > 0;
	}

	public long postCaptureSettleRemainingMs() {
		if (postCaptureSettleStartMs == 0L) {
			return 0L;
		}
		long elapsed = Math.max(0L, System.currentTimeMillis() - postCaptureSettleStartMs);
		return Math.max(0L, postCaptureSettleMinMs - elapsed);
	}

	public int postCaptureSettleWorldRendersRemaining() {
		return Math.max(0, postCaptureSettleWorldRendersRemaining);
	}

	public PanoramaCaptureOutcome lastOutcome() {
		return lastOutcome;
	}

	public boolean shouldLockVirtualCameraPosition() {
		return useVirtualCamera && (stage == Stage.PREPARING || stage == Stage.RENDERING);
	}

	public double virtualCameraX() {
		return virtualCameraX;
	}

	public double virtualCameraY() {
		return virtualCameraY;
	}

	public double virtualCameraZ() {
		return virtualCameraZ;
	}

	public boolean startCapture() {
		Minecraft client = Minecraft.getInstance();
		if (client != null && client.player != null) {
			// Use a virtual camera at the current eye position to avoid hand rendering / eye-height drift.
			return startCaptureInternal(client.player.getEyePosition(), client.player.getYRot(), client.player.getXRot(), true, null);
		}
		return false;
	}

	public boolean startCaptureAt(Vec3 cameraPos, float baseYaw, float basePitch) {
		return startCaptureAt(cameraPos, baseYaw, basePitch, null);
	}

	public boolean startCaptureAt(Vec3 cameraPos, float baseYaw, float basePitch, PanoramaCaptureContext captureContext) {
		if (cameraPos == null) {
			return startCapture();
		}
		return startCaptureInternal(cameraPos, baseYaw, basePitch, true, captureContext);
	}

	private boolean startCaptureInternal(Vec3 cameraPos, float baseYaw, float basePitch, boolean useVirtualCamera, PanoramaCaptureContext captureContext) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.level == null || client.player == null) {
			return false;
		}
		if (isCapturing()) {
			return false;
		}

		this.sessionId++;
		this.cancelRequested = false;
		this.screenshotPending = false;
		this.clientStateCaptured = false;
		this.captureRenderStateApplied = false;
		this.cameraPanoramicModeCaptured = false;
		this.currentCaptureSaved = false;
		this.currentCaptureCancelled = false;
		this.currentCaptureFailure = null;
		clearPostCaptureSettle();

		this.config = PanoramaCaptureClient.CONFIG.get().sanitized();
		this.coverage = this.config.coverage;
		this.postCaptureSettleMinMs = this.config.routeShaderSettleMinMs();
		this.postCaptureSettleWorldRendersTarget = this.config.routeShaderSettleWorldRenders();
		this.timestamp = FILE_TIME_FORMAT.format(LocalDateTime.now());
		this.capturedAt = Instant.now().toString();

		this.useVirtualCamera = useVirtualCamera;
		if (useVirtualCamera) {
			this.virtualCameraX = cameraPos.x;
			this.virtualCameraY = cameraPos.y;
			this.virtualCameraZ = cameraPos.z;
			this.captureYaw = baseYaw;
			this.capturePitch = basePitch;
			this.renderPitch = 0.0f;
		} else {
			this.virtualCameraX = 0.0;
			this.virtualCameraY = 0.0;
			this.virtualCameraZ = 0.0;
			this.captureYaw = client.player.getYRot();
			this.capturePitch = client.player.getXRot();
			this.renderPitch = 0.0f;
		}

		double metaX = useVirtualCamera ? this.virtualCameraX : client.player.getX();
		double metaY = useVirtualCamera ? this.virtualCameraY : client.player.getY();
		double metaZ = useVirtualCamera ? this.virtualCameraZ : client.player.getZ();
		this.posFx = metaX;
		this.posFy = metaY;
		this.posFz = metaZ;
		this.posX = Math.round((float) metaX);
		this.posY = Math.round((float) metaY);
		this.posZ = Math.round((float) metaZ);

		this.worldName = resolveWorldName(client);
		this.dimensionId = client.level.dimension().identifier().toString();
		this.ptime = PanoramaTime.toPTime(client.level.getOverworldClockTime());
		this.captureContext = captureContext != null
			? captureContext
			: PanoramaCaptureContext.manual(this.dimensionId, this.posFx, this.posFy, this.posFz);
		this.panoId = PanoramaIds.newPanoId(this.captureContext.nodeId(), this.capturedAt);

		this.faceIndex = 0;
		this.faces = new NativeImage[CUBEMAP_FACE_COUNT];
		this.outputImage = null;

		this.previousScreen = client.gui.screen();
		this.previousHudHidden = client.gui.hud.isHidden();
		this.previousCameraEntity = client.getCameraEntity();

		LocalPlayer player = client.player;
		this.previousPlayerYaw = player.getYRot();
		this.previousPlayerPitch = player.getXRot();
		this.previousPlayerLastYaw = player.yRotO;
		this.previousPlayerLastPitch = player.xRotO;
		this.clientStateCaptured = true;

		if (!client.gui.hud.isHidden()) {
			client.gui.hud.toggle();
		}
		client.gui.setScreen(new PanoramaCaptureOverlayScreen(this));

		this.overlayLine1 = Component.translatable("text.panorama_capture.capture.preparing");
		this.overlayLine2 = Component.literal(String.format(java.util.Locale.ROOT,
			"[Panorama] Spot: %.3f %.3f %.3f (rounded %d %d %d) yaw=%.1f pitch=%.1f (renderPitch=%.1f)",
			this.posFx, this.posFy, this.posFz,
			this.posX, this.posY, this.posZ,
			this.captureYaw, this.capturePitch, this.renderPitch
		));
		this.stage = Stage.PREPARING;
		return true;
	}

	public void requestCancel() {
		this.cancelRequested = true;
	}

	public Component overlayLine1() {
		return overlayLine1;
	}

	public Component overlayLine2() {
		return overlayLine2;
	}

	private Component routeProgressDetails() {
		if (captureContext == null
			|| !"route".equals(captureContext.captureMode())
			|| captureContext.routePointNumber() == null
			|| captureContext.routePointCount() == null) {
			return null;
		}
		return Component.translatable(
			"text.panorama_capture.capture.route_progress",
			captureContext.routePointNumber(),
			captureContext.routePointCount()
		);
	}

	public void tick(Minecraft client) {
		if (stage == Stage.IDLE) {
			return;
		}

		if (client.level == null || client.player == null) {
			currentCaptureFailure = "World or player became unavailable";
			finish(client);
			return;
		}

		if (cancelRequested) {
			currentCaptureCancelled = true;
			currentCaptureFailure = "Capture cancelled";
			finish(client);
			return;
		}

		try {
			switch (stage) {
				case PREPARING -> prepare(client);
				case RENDERING -> scheduleNextFace(client);
				case CONVERTING -> convert();
				case SAVING -> save(client);
				default -> {
				}
			}
		} catch (Throwable t) {
			PanoramaCaptureClient.LOGGER.error("Panorama capture failed", t);
			currentCaptureFailure = failureMessage(t);
			finish(client);
		}
	}

	private void prepare(Minecraft client) {
		Window window = client.getWindow();
		RenderTarget framebuffer = client.gameRenderer.mainRenderTarget();

		this.previousWindowFramebufferWidth = window.getWidth();
		this.previousWindowFramebufferHeight = window.getHeight();
		this.previousFramebufferWidth = framebuffer.width;
		this.previousFramebufferHeight = framebuffer.height;
		this.previousBlockOutlineEnabled = ((GameRendererAccessor) (Object) client.gameRenderer).getBlockOutlineEnabled();
		this.captureRenderStateApplied = true;

		int faceSize = config.cubemapFaceSize();

		client.gameRenderer.setRenderBlockOutline(false);
		applyCaptureRenderOptions(client.options);
		Camera camera = client.gameRenderer.mainCamera();
		this.previousCameraPanoramicMode = camera.isPanoramicMode();
		this.cameraPanoramicModeCaptured = true;
		camera.enablePanoramicMode();

		if (useVirtualCamera) {
			ensureVirtualCamera(client);
			client.setCameraEntity(virtualCameraEntity);
		}

		window.setWidth(faceSize);
		window.setHeight(faceSize);
		framebuffer.resize(faceSize, faceSize);

		overlayLine1 = Component.translatable("text.panorama_capture.capture.rendering", 1, CUBEMAP_FACE_COUNT);
		overlayLine2 = Component.literal(String.format(java.util.Locale.ROOT,
			"[Panorama] Spot: %.3f %.3f %.3f (rounded %d %d %d)",
			this.posFx, this.posFy, this.posFz,
			this.posX, this.posY, this.posZ
		));

		// Let the normal render loop render at least one frame after we change framebuffer/camera/options.
		this.warmupWorldRendersRemaining = 1;
		this.panoramaPrewarmPassesRemaining = INITIAL_PANORAMA_PREWARM_PASSES;
		this.panoramaPrewarmFaceIndex = 0;
		stage = Stage.RENDERING;
	}

	private void scheduleNextFace(Minecraft client) {
		int total = CUBEMAP_FACE_COUNT;

		if (panoramaPrewarmPassesRemaining > 0) {
			schedulePrewarmFace(client, total);
			return;
		}

		if (faceIndex >= total && !screenshotPending) {
			stage = Stage.CONVERTING;
			overlayLine1 = Component.translatable("text.panorama_capture.capture.converting");
			overlayLine2 = null;
			return;
		}

		if (screenshotPending) {
			return;
		}
		if (awaitingWorldRender) {
			return;
		}

		PanoramaCubemapFace face = CUBEMAP_FACES[faceIndex];

		overlayLine1 = Component.translatable("text.panorama_capture.capture.rendering", faceIndex + 1, total);
		overlayLine2 = routeProgressDetails();

		Entity cameraEntity = client.getCameraEntity();
		if (cameraEntity == null) {
			cameraEntity = client.player;
		}
		if (useVirtualCamera) {
			ensureVirtualCamera(client);
			virtualCameraEntity.snapTo(virtualCameraX, virtualCameraY, virtualCameraZ);
			cameraEntity = virtualCameraEntity;
			client.setCameraEntity(cameraEntity);

			double dx = cameraEntity.getX() - virtualCameraX;
			double dy = cameraEntity.getY() - virtualCameraY;
			double dz = cameraEntity.getZ() - virtualCameraZ;
			double distSq = dx * dx + dy * dy + dz * dz;
			if (distSq > 1.0e-6) {
				overlayLine2 = Component.literal(String.format(java.util.Locale.ROOT,
					"[Panorama] Spot drift: (%.4f %.4f %.4f)",
					dx, dy, dz
				));
			}
		}

		// Schedule: the next normal GameRenderer#renderWorld will render this face into the resized framebuffer.
		this.scheduledCameraEntity = cameraEntity;
		this.scheduledFace = face;
		applyBaseCameraRotation(cameraEntity, captureYaw, renderPitch);
		applyFaceRotation(cameraEntity, captureYaw, renderPitch, face);
		this.awaitingWorldRender = true;
		// Let one world frame settle after a 90deg camera jump (helps shader/TAA/post-processing pipelines).
		this.perFaceWarmupWorldRendersRemaining = 1;
	}

	private void schedulePrewarmFace(Minecraft client, int total) {
		if (screenshotPending || awaitingWorldRender) {
			return;
		}

		if (panoramaPrewarmFaceIndex >= total) {
			panoramaPrewarmPassesRemaining--;
			panoramaPrewarmFaceIndex = 0;
			if (panoramaPrewarmPassesRemaining <= 0) {
				overlayLine1 = Component.translatable("text.panorama_capture.capture.rendering", 1, total);
				overlayLine2 = null;
				return;
			}
		}

		PanoramaCubemapFace face = CUBEMAP_FACES[panoramaPrewarmFaceIndex];
		overlayLine1 = Component.translatable("text.panorama_capture.capture.warming_panorama", panoramaPrewarmFaceIndex + 1, total);
		overlayLine2 = routeProgressDetails();

		Entity cameraEntity = client.getCameraEntity();
		if (cameraEntity == null) {
			cameraEntity = client.player;
		}
		if (useVirtualCamera) {
			ensureVirtualCamera(client);
			virtualCameraEntity.snapTo(virtualCameraX, virtualCameraY, virtualCameraZ);
			cameraEntity = virtualCameraEntity;
			client.setCameraEntity(cameraEntity);
		}

		this.scheduledCameraEntity = cameraEntity;
		this.scheduledFace = face;
		applyBaseCameraRotation(cameraEntity, captureYaw, renderPitch);
		applyFaceRotation(cameraEntity, captureYaw, renderPitch, face);
		this.awaitingWorldRender = true;
		this.perFaceWarmupWorldRendersRemaining = 1;
	}

	/**
	 * Called from {@code GameRenderer#renderWorld} via mixin.
	 * Captures the framebuffer before any UI overlays render.
	 */
	public void onRenderWorldTail(Minecraft client) {
		if (client == null) {
			return;
		}
		tickPostCaptureSettle();
		if (stage != Stage.RENDERING) {
			return;
		}
		if (cancelRequested) {
			return;
		}
		if (client.level == null || client.player == null) {
			return;
		}
		if (!awaitingWorldRender || screenshotPending) {
			return;
		}

		if (warmupWorldRendersRemaining > 0) {
			warmupWorldRendersRemaining--;
			return;
		}
		if (perFaceWarmupWorldRendersRemaining > 0) {
			perFaceWarmupWorldRendersRemaining--;
			return;
		}
		if (!client.levelRenderer.hasRenderedAllSections()) {
			overlayLine1 = Component.translatable(
				"text.panorama_capture.capture.waiting_renderer",
				panoramaPrewarmPassesRemaining > 0 ? panoramaPrewarmFaceIndex + 1 : faceIndex + 1,
				CUBEMAP_FACE_COUNT
			);
			overlayLine2 = routeProgressDetails();
			return;
		}

		if (panoramaPrewarmPassesRemaining > 0) {
			awaitingWorldRender = false;
			panoramaPrewarmFaceIndex++;
			scheduledCameraEntity = null;
			scheduledFace = null;
			return;
		}

		int currentSession = sessionId;
		PanoramaCubemapFace face = scheduledFace;

		screenshotPending = true;
		awaitingWorldRender = false;

		Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), 1, image -> {
			Minecraft minecraftClient = Minecraft.getInstance();
			if (minecraftClient != null) {
				minecraftClient.execute(() -> onFaceCaptured(currentSession, face, image));
				return;
			}
			onFaceCaptured(currentSession, face, image);
		});
	}

	private void onFaceCaptured(int sessionId, PanoramaCubemapFace face, NativeImage image) {
		if (this.sessionId != sessionId || this.stage != Stage.RENDERING) {
			image.close();
			return;
		}

		this.faces[face.index()] = image;
		this.faceIndex++;
		this.screenshotPending = false;
		this.scheduledCameraEntity = null;
		this.scheduledFace = null;
	}

	private static void applyBaseCameraRotation(Entity entity, float yaw, float pitch) {
		entity.setYRot(yaw);
		entity.setXRot(pitch);
		// Avoid interpolation drift when taking sequential cubemap faces.
		entity.yRotO = yaw;
		entity.xRotO = pitch;
	}

	private static void applyFaceRotation(Entity entity, float baseYaw, float basePitch, PanoramaCubemapFace face) {
		float yaw = switch (face) {
			case FRONT -> baseYaw;
			case RIGHT -> wrapYaw(baseYaw + 90.0f);
			case BACK -> wrapYaw(baseYaw + 180.0f);
			case LEFT -> wrapYaw(baseYaw - 90.0f);
			case UP, DOWN -> baseYaw;
		};

		// Keep side faces on the same horizon as FRONT.
		// UP/DOWN use +/-90 from base pitch, clamped to legal camera pitch.
		float pitch = switch (face) {
			case FRONT, RIGHT, BACK, LEFT -> basePitch;
			case UP -> Math.max(-90.0f, basePitch - 90.0f);
			case DOWN -> Math.min(90.0f, basePitch + 90.0f);
		};

		entity.setYRot(yaw);
		entity.setXRot(pitch);
		entity.yRotO = yaw;
		entity.xRotO = pitch;
	}

	private static float wrapYaw(float yaw) {
		float wrapped = yaw % 360.0f;
		return (wrapped < 0.0f) ? (wrapped + 360.0f) : wrapped;
	}


	private void convert() {
		if (screenshotPending) {
			return;
		}

		outputImage = PanoramaEquirectangularConverter.convert(faces, config.width, config.height());
		overlayLine1 = Component.translatable("text.panorama_capture.capture.saving");
		overlayLine2 = null;
		stage = Stage.SAVING;
	}

	private void save(Minecraft client) {
		Path dir = PanoramaPaths.panoramasDir();
		try {
			Files.createDirectories(dir);
		} catch (IOException e) {
			throw new RuntimeException("Failed to create output dir: " + dir, e);
		}

		String worldFilePart = sanitizeFilePart(this.worldName);
		String baseName = String.format(
			"pano_%s_%d_%d_%d_%d_%s",
			worldFilePart,
			posX,
			posY,
			posZ,
			coverage,
			timestamp
		);

		if (config.debugDumpCubemapFaces) {
			dumpCubemapFaces(dir, baseName);
		}

		Path jsonPath = dir.resolve(baseName + ".json");
		SavedImage savedImage = null;
		Path temporaryJsonPath = null;
		try {
			savedImage = writeImageToTemporary(dir, baseName);
			temporaryJsonPath = createTemporaryOutput(dir, baseName, ".json.part");
			writeMetadata(temporaryJsonPath);
			commitSavedFiles(savedImage, temporaryJsonPath, jsonPath);
		} catch (IOException e) {
			deleteQuietly(savedImage == null ? null : savedImage.temporaryPath());
			deleteQuietly(temporaryJsonPath);
			throw new RuntimeException("Failed to commit panorama files", e);
		} catch (RuntimeException | Error e) {
			deleteQuietly(savedImage == null ? null : savedImage.temporaryPath());
			deleteQuietly(temporaryJsonPath);
			throw e;
		}
		this.currentCaptureSaved = true;

		if (client.player != null) {
			client.player.sendSystemMessage(Component.literal("[Panorama] Saved:"));
			client.player.sendSystemMessage(Component.literal(savedImage.fileName()));
		}

		finish(client);
	}

	private void dumpCubemapFaces(Path dir, String baseName) {
		if (faces == null) {
			return;
		}

		for (PanoramaCubemapFace face : CUBEMAP_FACES) {
			NativeImage image = faces[face.index()];
			if (image == null) {
				continue;
			}

			Path out = dir.resolve(baseName + "_face_" + face.name() + ".png");
			try {
				image.writeToFile(out);
			} catch (IOException e) {
				PanoramaCaptureClient.LOGGER.warn("Failed to write cubemap face: {}", out, e);
			}
		}
	}

	private record SavedImage(Path temporaryPath, Path path, String fileName) {
	}

	private SavedImage writeImageToTemporary(Path dir, String baseName) {
		if (outputImage == null) {
			throw new IllegalStateException("No output image");
		}

		if (config.format == kr.playcity.panorama.config.PanoramaImageFormat.JPG) {
			String jpgName = baseName + ".jpg";
			Path jpgPath = dir.resolve(jpgName);
			Path temporaryJpgPath = createTemporaryOutput(dir, baseName, ".jpg.part");
			if (writeJpgIfAvailable(temporaryJpgPath, config.jpgQuality)) {
				return new SavedImage(temporaryJpgPath, jpgPath, jpgName);
			}
		}

		String pngName = baseName + ".png";
		Path pngPath = dir.resolve(pngName);
		Path temporaryPngPath = createTemporaryOutput(dir, baseName, ".png.part");
		try {
			writePng(temporaryPngPath);
			return new SavedImage(temporaryPngPath, pngPath, pngName);
		} catch (RuntimeException | Error e) {
			deleteQuietly(temporaryPngPath);
			throw e;
		}
	}

	private static void commitSavedFiles(SavedImage image, Path temporaryJsonPath, Path jsonPath) throws IOException {
		moveNew(image.temporaryPath(), image.path());
		try {
			moveNew(temporaryJsonPath, jsonPath);
		} catch (IOException e) {
			deleteQuietly(image.path());
			throw e;
		}
	}

	private static void moveNew(Path source, Path target) throws IOException {
		Files.move(source, target);
	}

	private static Path createTemporaryOutput(Path directory, String baseName, String suffix) {
		try {
			return Files.createTempFile(directory, baseName + ".", suffix);
		} catch (IOException e) {
			throw new RuntimeException("Failed to create a temporary output file", e);
		}
	}

	private static void deleteQuietly(Path path) {
		if (path == null) {
			return;
		}
		try {
			Files.deleteIfExists(path);
		} catch (IOException ignored) {
		}
	}

	private void writePng(Path path) {
		try {
			outputImage.writeToFile(path);
		} catch (IOException e) {
			throw new RuntimeException("Failed to write image: " + path, e);
		}
	}

	private boolean writeJpgIfAvailable(Path path, int quality) {
		try {
			Class<?> writerClass = Class.forName("kr.playcity.panorama.io.PanoramaJpegWriter");
			var method = writerClass.getMethod("writeJpg", NativeImage.class, Path.class, int.class);
			method.invoke(null, this.outputImage, path, quality);
			return true;
		} catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException e) {
			deleteQuietly(path);
			PanoramaCaptureClient.LOGGER.warn("JPG output is not available, falling back to PNG", e);
			return false;
		} catch (InvocationTargetException e) {
			deleteQuietly(path);
			PanoramaCaptureClient.LOGGER.warn("Failed to write JPG, falling back to PNG", e.getCause());
			return false;
		} catch (Throwable t) {
			deleteQuietly(path);
			PanoramaCaptureClient.LOGGER.warn("Failed to write JPG, falling back to PNG", t);
			return false;
		}
	}

	private void writeMetadata(Path path) {
		PanoramaMetadata metadata = new PanoramaMetadata(
			2,
			PanoramaCaptureClient.MOD_ID,
			FabricLoaderCompat.getModVersion(PanoramaCaptureClient.MOD_ID),
			this.worldName,
			this.dimensionId,
			this.posX,
			this.posY,
			this.posZ,
			this.posFx,
			this.posFy,
			this.posFz,
			this.captureYaw,
			this.capturePitch,
			this.renderPitch,
			this.coverage,
			this.ptime,
			this.panoId,
			this.captureContext.nodeId(),
			this.captureContext.nodeId(),
			"capture-source",
			this.captureContext.captureRunId(),
			this.captureContext.captureSegmentId(),
			this.captureContext.sequenceIndex(),
			this.captureContext.captureMode(),
			this.captureContext.navigationKind(),
			this.captureContext.isPathable(),
			this.capturedAt,
			this.captureContext.routeName(),
			this.captureContext.routePointNumber(),
			this.captureContext.routePointCount(),
			this.captureContext.previousNodeId(),
			this.captureContext.nextNodeId(),
			this.captureContext.routeFingerprint(),
			this.captureContext.routeDistanceFromStart(),
			this.captureContext.routeTotalDistance(),
			this.captureContext.plannedX(),
			this.captureContext.plannedY(),
			this.captureContext.plannedZ(),
			"route".equals(this.captureContext.navigationKind()) ? "sequence-spatial" : "spatial",
			this.captureContext.quality(),
			this.captureContext.canonicalX(),
			this.captureContext.canonicalY(),
			this.captureContext.canonicalZ(),
			true
		);

		try {
			Files.writeString(path, GSON.toJson(metadata), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new RuntimeException("Failed to write metadata: " + path, e);
		}
	}

	private void finish(Minecraft client) {
		boolean shouldSettle = captureRenderStateApplied;
		boolean success = currentCaptureSaved;
		boolean cancelled = currentCaptureCancelled;
		String nodeId = captureContext == null ? null : captureContext.nodeId();
		String message = success
			? "Capture saved"
			: (currentCaptureFailure == null ? "Capture ended before files were saved" : currentCaptureFailure);
		try {
			restoreClientState(client);
		} finally {
			closeResources();
			stage = Stage.IDLE;
			lastOutcome = new PanoramaCaptureOutcome(++outcomeSequence, success, cancelled, nodeId, message);
			if (shouldSettle) {
				beginPostCaptureSettle();
			} else {
				clearPostCaptureSettle();
			}
		}
	}

	private void beginPostCaptureSettle() {
		if (postCaptureSettleMinMs <= 0L && postCaptureSettleWorldRendersTarget <= 0) {
			clearPostCaptureSettle();
			return;
		}
		postCaptureSettleStartMs = System.currentTimeMillis();
		postCaptureSettleWorldRendersRemaining = postCaptureSettleWorldRendersTarget;
	}

	private void clearPostCaptureSettle() {
		postCaptureSettleStartMs = 0L;
		postCaptureSettleWorldRendersRemaining = 0;
	}

	private void tickPostCaptureSettle() {
		if (postCaptureSettleStartMs == 0L) {
			return;
		}
		if (postCaptureSettleWorldRendersRemaining > 0) {
			postCaptureSettleWorldRendersRemaining--;
		}
		if (!isSettlingAfterCapture()) {
			clearPostCaptureSettle();
		}
	}

	private void restoreClientState(Minecraft client) {
		if (client == null || !clientStateCaptured) {
			return;
		}

		restoreCaptureRenderOptions(client.options);
		if (cameraPanoramicModeCaptured) {
			Camera camera = client.gameRenderer.mainCamera();
			if (previousCameraPanoramicMode) {
				camera.enablePanoramicMode();
			} else {
				camera.disablePanoramicMode();
			}
		}
		if (client.gui.hud.isHidden() != previousHudHidden) {
			client.gui.hud.toggle();
		}

		LocalPlayer player = client.player;
		if (player != null) {
			player.setYRot(previousPlayerYaw);
			player.setXRot(previousPlayerPitch);
			player.yRotO = previousPlayerLastYaw;
			player.xRotO = previousPlayerLastPitch;
		}

		if (previousCameraEntity != null) {
			client.setCameraEntity(previousCameraEntity);
		} else if (player != null) {
			client.setCameraEntity(player);
		}

		if (captureRenderStateApplied) {
			Window window = client.getWindow();
			RenderTarget framebuffer = client.gameRenderer.mainRenderTarget();
			window.setWidth(previousWindowFramebufferWidth);
			window.setHeight(previousWindowFramebufferHeight);
			framebuffer.resize(previousFramebufferWidth, previousFramebufferHeight);
			client.gameRenderer.setRenderBlockOutline(previousBlockOutlineEnabled);
		}

		client.gui.setScreen(previousScreen);
	}

	private void applyCaptureRenderOptions(Options options) {
		if (options == null) {
			return;
		}
		// Force stable, cubemap-friendly render settings during capture.
		try {
			if (previousPerspective == null) {
				previousPerspective = options.getCameraType();
			}
			options.setCameraType(CameraType.FIRST_PERSON);
		} catch (Throwable ignored) {
		}
		try {
			OptionInstance<Integer> fov = options.fov();
			if (previousFov == null) {
				previousFov = fov.get();
			}
			fov.set(90);
		} catch (Throwable ignored) {
		}
		try {
			OptionInstance<Boolean> bob = options.bobView();
			if (previousBobView == null) {
				previousBobView = bob.get();
			}
			bob.set(false);
		} catch (Throwable ignored) {
		}
		try {
			OptionInstance<Double> effects = options.fovEffectScale();
			if (previousFovEffectsScale == null) {
				previousFovEffectsScale = effects.get();
			}
			effects.set(0.0);
		} catch (Throwable ignored) {
		}
	}

	private void restoreCaptureRenderOptions(Options options) {
		if (options == null) {
			previousFov = null;
			previousBobView = null;
			previousFovEffectsScale = null;
			previousPerspective = null;
			return;
		}

		try {
			if (previousPerspective != null) {
				options.setCameraType(previousPerspective);
			}
		} catch (Throwable ignored) {
		} finally {
			previousPerspective = null;
		}

		try {
			if (previousFov != null) {
				options.fov().set(previousFov);
			}
		} catch (Throwable ignored) {
		} finally {
			previousFov = null;
		}

		try {
			if (previousBobView != null) {
				options.bobView().set(previousBobView);
			}
		} catch (Throwable ignored) {
		} finally {
			previousBobView = null;
		}

		try {
			if (previousFovEffectsScale != null) {
				options.fovEffectScale().set(previousFovEffectsScale);
			}
		} catch (Throwable ignored) {
		} finally {
			previousFovEffectsScale = null;
		}
	}

	private void closeResources() {
		this.cancelRequested = false;
		this.screenshotPending = false;
		this.awaitingWorldRender = false;
		this.overlayLine1 = null;
		this.overlayLine2 = null;
		this.previousScreen = null;
		this.previousCameraEntity = null;
		this.clientStateCaptured = false;
		this.captureRenderStateApplied = false;
		this.previousBlockOutlineEnabled = false;
		this.previousCameraPanoramicMode = false;
		this.cameraPanoramicModeCaptured = false;
		this.useVirtualCamera = false;
		this.virtualCameraEntity = null;
		this.virtualCameraWorldRef = null;
		this.posFx = 0.0;
		this.posFy = 0.0;
		this.posFz = 0.0;
		this.capturedAt = null;
		this.panoId = null;
		this.captureContext = null;
		this.warmupWorldRendersRemaining = 0;
		this.perFaceWarmupWorldRendersRemaining = 0;
		this.panoramaPrewarmPassesRemaining = 0;
		this.panoramaPrewarmFaceIndex = 0;
		this.scheduledCameraEntity = null;
		this.scheduledFace = null;
		this.previousFov = null;
		this.previousBobView = null;
		this.previousFovEffectsScale = null;
		this.previousPerspective = null;
		this.currentCaptureSaved = false;
		this.currentCaptureCancelled = false;
		this.currentCaptureFailure = null;

		if (faces != null) {
			for (int i = 0; i < faces.length; i++) {
				if (faces[i] != null) {
					faces[i].close();
					faces[i] = null;
				}
			}
			faces = null;
		}

		if (outputImage != null) {
			outputImage.close();
			outputImage = null;
		}
	}

	private static String failureMessage(Throwable throwable) {
		String message = throwable.getMessage();
		if (message == null || message.isBlank()) {
			return throwable.getClass().getSimpleName();
		}
		return throwable.getClass().getSimpleName() + ": " + message;
	}

	private void ensureVirtualCamera(Minecraft client) {
		if (!useVirtualCamera) {
			return;
		}
		if (client == null || client.level == null) {
			return;
		}
		// Avoid calling Entity#getWorld() because intermediary names differ between 1.21.8 and 1.21.10.
		// Track the world reference ourselves.
		if (virtualCameraEntity == null || virtualCameraWorldRef != client.level) {
			virtualCameraEntity = new Marker(EntityTypes.MARKER, client.level);
			virtualCameraWorldRef = client.level;
			try {
				virtualCameraEntity.snapTo(virtualCameraX, virtualCameraY, virtualCameraZ);
			} catch (Throwable ignored) {
				try {
					virtualCameraEntity.setPos(virtualCameraX, virtualCameraY, virtualCameraZ);
				} catch (Throwable ignored2) {
				}
			}
		}
	}

	private static String resolveWorldName(Minecraft client) {
		if (client.isLocalServer()) {
			if (client.getSingleplayerServer() != null) {
				return client.getSingleplayerServer().getWorldData().getLevelName();
			}
			return "singleplayer";
		}

		ServerData info = client.getCurrentServer();
		if (info == null) {
			return "multiplayer";
		}
		return stripPort(info.ip);
	}

	private static String stripPort(String address) {
		if (address == null) {
			return "server";
		}
		String trimmed = address.trim();
		if (trimmed.isEmpty()) {
			return "server";
		}

		if (trimmed.startsWith("[") && trimmed.contains("]")) {
			int end = trimmed.indexOf(']');
			return trimmed.substring(1, end);
		}

		int colonIndex = trimmed.lastIndexOf(':');
		if (colonIndex <= 0) {
			return trimmed;
		}
		String portPart = trimmed.substring(colonIndex + 1);
		if (portPart.chars().allMatch(Character::isDigit)) {
			return trimmed.substring(0, colonIndex);
		}
		return trimmed;
	}

	private static String sanitizeFilePart(String input) {
		StringBuilder out = new StringBuilder(input.length());
		for (int i = 0; i < input.length(); i++) {
			char c = input.charAt(i);
			if ((c >= 'a' && c <= 'z')
				|| (c >= 'A' && c <= 'Z')
				|| (c >= '0' && c <= '9')
				|| c == '.'
				|| c == '_'
				|| c == '-') {
				out.append(c);
			} else {
				out.append('_');
			}
		}

		String sanitized = out.toString();
		while (sanitized.contains("__")) {
			sanitized = sanitized.replace("__", "_");
		}
		return sanitized;
	}

}
