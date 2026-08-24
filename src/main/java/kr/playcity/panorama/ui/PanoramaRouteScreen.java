package kr.playcity.panorama.ui;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.config.PanoramaConfig;
import kr.playcity.panorama.route.PanoramaRouteController;
import kr.playcity.panorama.route.PanoramaRouteIO;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

public final class PanoramaRouteScreen extends Screen {
	private static final int CONTENT_WIDTH = 300;
	private static final int ROW_HEIGHT = 24;
	private static final int TAB_GAP = 2;

	private enum Page {
		RECORD,
		CAPTURE,
		OPTIONS,
		FILE
	}

	private final Screen parent;
	private final PanoramaRouteController controller;
	private final List<Button> routeMutationButtons = new ArrayList<>();

	private Page page = Page.RECORD;
	private String spacingDraft;
	private String fileNameDraft;

	private EditBox spacingField;
	private EditBox fileField;
	private Button autoMoveButton;
	private Button cameraOnlyButton;
	private Button cameraWarmupButton;
	private Button chunkWaitButton;
	private Button chunkRadiusButton;
	private Button shaderSettleButton;
	private Button recordButton;
	private Button clearButton;
	private Button firstTargetButton;
	private Button previousTargetButton;
	private Button nearestTargetButton;
	private Button nextTargetButton;
	private Button startFirstButton;
	private Button startFromTargetButton;
	private Button resumeSavedButton;
	private Button resumeNearestButton;
	private Button retryCurrentButton;
	private Button skipCurrentButton;
	private Button stopCaptureButton;
	private long clearConfirmUntilMs;
	private int refreshTicks;

	public PanoramaRouteScreen(Screen parent) {
		super(Component.translatable("text.panorama_capture.route.title"));
		this.parent = parent;
		this.controller = PanoramaCaptureClient.ROUTE;
		refreshDraftsFromRoute();
	}

	@Override
	protected void init() {
		resetWidgetReferences();
		this.routeMutationButtons.clear();

		int x = (this.width - CONTENT_WIDTH) / 2;
		addTabs(x, 26);

		int contentY = 52;
		switch (page) {
			case RECORD -> buildRecordPage(x, contentY);
			case CAPTURE -> buildCapturePage(x, contentY);
			case OPTIONS -> buildOptionsPage(x, contentY);
			case FILE -> buildFilePage(x, contentY);
		}

		this.addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
			.bounds(x, this.height - 24, CONTENT_WIDTH, 20)
			.build());
		refreshControlStates();
	}

	private void addTabs(int x, int y) {
		int tabWidth = (CONTENT_WIDTH - TAB_GAP * 3) / 4;
		addTab(Page.RECORD, "text.panorama_capture.route.tab.record", x, y, tabWidth);
		addTab(Page.CAPTURE, "text.panorama_capture.route.tab.capture", x + tabWidth + TAB_GAP, y, tabWidth);
		addTab(Page.OPTIONS, "text.panorama_capture.route.tab.options", x + (tabWidth + TAB_GAP) * 2, y, tabWidth);
		addTab(Page.FILE, "text.panorama_capture.route.tab.file", x + (tabWidth + TAB_GAP) * 3, y, tabWidth);
	}

	private void addTab(Page target, String translationKey, int x, int y, int width) {
		Button button = Button.builder(Component.translatable(translationKey), b -> switchPage(target))
			.bounds(x, y, width, 20)
			.build();
		button.active = page != target;
		this.addRenderableWidget(button);
	}

	private void buildRecordPage(int x, int y) {
		this.spacingField = new EditBox(this.font, x + 88, y, CONTENT_WIDTH - 88, 20, Component.empty());
		this.spacingField.setValue(spacingDraft);
		this.spacingField.setTooltip(Tooltip.create(Component.translatable("text.panorama_capture.route.spacing.tooltip")));
		this.spacingField.setResponder(value -> {
			spacingDraft = value;
			updateSpacingFieldColor();
		});
		this.addRenderableWidget(this.spacingField);
		updateSpacingFieldColor();

		y += ROW_HEIGHT;
		this.recordButton = Button.builder(recordLabel(), b -> {
			if (controller.isRecording()) {
				controller.stopRecording(this.minecraft);
			} else {
				controller.startRecording(this.minecraft, readSpacing());
			}
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		addMutationButton(this.recordButton);

		y += ROW_HEIGHT;
		int half = (CONTENT_WIDTH - 4) / 2;
		addMutationButton(Button.builder(Component.translatable("text.panorama_capture.route.point.add"), b -> {
			controller.addPointNow(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, half, 20).build());
		addMutationButton(Button.builder(Component.translatable("text.panorama_capture.route.point.undo"), b -> {
			controller.undoLast(this.minecraft);
			refreshControlStates();
		}).bounds(x + half + 4, y, half, 20).build());

		y += ROW_HEIGHT;
		addMutationButton(Button.builder(Component.translatable("text.panorama_capture.route.point.remove_nearest"), b -> {
			controller.removeNearest(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build());

		y += ROW_HEIGHT;
		addMutationButton(Button.builder(Component.translatable("text.panorama_capture.route.point.pass_last"), b -> {
			controller.togglePassLast(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, half, 20).build());
		addMutationButton(Button.builder(Component.translatable("text.panorama_capture.route.point.pass_nearest"), b -> {
			controller.togglePassNearest(this.minecraft);
			refreshControlStates();
		}).bounds(x + half + 4, y, half, 20).build());

		y += ROW_HEIGHT;
		this.clearButton = Button.builder(clearRouteLabel(), b -> {
			long now = System.currentTimeMillis();
			if (now <= clearConfirmUntilMs) {
				controller.clear(this.minecraft);
				clearConfirmUntilMs = 0L;
			} else {
				clearConfirmUntilMs = now + 3_000L;
			}
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		addMutationButton(this.clearButton);
	}

	private void buildCapturePage(int x, int y) {
		// Reserve three status lines above the action controls.
		y += 40;
		int quarter = (CONTENT_WIDTH - 12) / 4;
		this.firstTargetButton = Button.builder(Component.translatable("text.panorama_capture.route.target.first"), b -> {
			controller.selectFirstPoint(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, quarter, 20).build();
		this.addRenderableWidget(this.firstTargetButton);

		this.previousTargetButton = Button.builder(Component.translatable("text.panorama_capture.route.target.prev"), b -> {
			controller.selectPreviousPoint(this.minecraft);
			refreshControlStates();
		}).bounds(x + quarter + 4, y, quarter, 20).build();
		this.addRenderableWidget(this.previousTargetButton);

		this.nearestTargetButton = Button.builder(Component.translatable("text.panorama_capture.route.target.nearest"), b -> {
			controller.selectNearestPoint(this.minecraft);
			refreshControlStates();
		}).bounds(x + (quarter + 4) * 2, y, quarter, 20).build();
		this.addRenderableWidget(this.nearestTargetButton);

		this.nextTargetButton = Button.builder(Component.translatable("text.panorama_capture.route.target.next"), b -> {
			controller.selectNextPoint(this.minecraft);
			refreshControlStates();
		}).bounds(x + (quarter + 4) * 3, y, quarter, 20).build();
		this.addRenderableWidget(this.nextTargetButton);

		y += ROW_HEIGHT;
		int half = (CONTENT_WIDTH - 4) / 2;
		this.startFirstButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.from_first"), b ->
			startCaptureAndClose(() -> controller.startRouteCapture(this.minecraft)))
			.bounds(x, y, half, 20).build();
		this.addRenderableWidget(this.startFirstButton);

		this.startFromTargetButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.from_target"), b ->
			startCaptureAndClose(() -> controller.startRouteCaptureFromSelection(this.minecraft)))
			.bounds(x + half + 4, y, half, 20).build();
		this.addRenderableWidget(this.startFromTargetButton);

		y += ROW_HEIGHT;
		this.resumeSavedButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.resume_saved"), b ->
			startCaptureAndClose(() -> controller.resumeSavedProgress(this.minecraft)))
			.bounds(x, y, half, 20).build();
		this.addRenderableWidget(this.resumeSavedButton);

		this.resumeNearestButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.resume_nearest"), b ->
			startCaptureAndClose(() -> controller.startRouteCaptureFromNearest(this.minecraft)))
			.bounds(x + half + 4, y, half, 20).build();
		this.addRenderableWidget(this.resumeNearestButton);

		y += ROW_HEIGHT;
		this.retryCurrentButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.retry"), b -> {
			controller.retryCurrentPoint(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, half, 20).build();
		this.addRenderableWidget(this.retryCurrentButton);

		this.skipCurrentButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.skip"), b -> {
			controller.skipCurrentPoint(this.minecraft);
			refreshControlStates();
		}).bounds(x + half + 4, y, half, 20).build();
		this.addRenderableWidget(this.skipCurrentButton);

		y += ROW_HEIGHT;
		this.stopCaptureButton = Button.builder(Component.translatable("text.panorama_capture.route.capture.stop"), b -> {
			controller.stopRouteCapture(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.addRenderableWidget(this.stopCaptureButton);
	}

	private void buildOptionsPage(int x, int y) {
		this.autoMoveButton = Button.builder(autoMoveLabel(), b -> {
			controller.toggleAutoMove(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.addRenderableWidget(this.autoMoveButton);

		y += ROW_HEIGHT;
		this.cameraOnlyButton = Button.builder(cameraOnlyLabel(), b -> {
			controller.toggleCameraOnlyMode(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.addRenderableWidget(this.cameraOnlyButton);

		y += ROW_HEIGHT;
		this.cameraWarmupButton = Button.builder(cameraWarmupLabel(), b -> {
			controller.toggleCameraOnlyWarmup(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.addRenderableWidget(this.cameraWarmupButton);

		y += ROW_HEIGHT;
		this.chunkWaitButton = Button.builder(chunkWaitLabel(), b -> {
			controller.toggleChunkWait(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.addRenderableWidget(this.chunkWaitButton);

		y += ROW_HEIGHT;
		this.chunkRadiusButton = Button.builder(chunkRadiusLabel(), b -> {
			controller.cycleChunkWaitRadius(this.minecraft);
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.chunkRadiusButton.setTooltip(Tooltip.create(Component.translatable("text.panorama_capture.route.chunk_radius.tooltip")));
		this.addRenderableWidget(this.chunkRadiusButton);

		y += ROW_HEIGHT;
		this.shaderSettleButton = Button.builder(shaderSettleLabel(), b -> {
			cycleShaderSettleLevel();
			refreshControlStates();
		}).bounds(x, y, CONTENT_WIDTH, 20).build();
		this.addRenderableWidget(this.shaderSettleButton);
	}

	private void buildFilePage(int x, int y) {
		this.fileField = new EditBox(this.font, x + 72, y, CONTENT_WIDTH - 72, 20, Component.empty());
		this.fileField.setValue(fileNameDraft);
		this.fileField.setTooltip(Tooltip.create(Component.translatable("text.panorama_capture.route.file.tooltip")));
		this.fileField.setResponder(value -> fileNameDraft = value);
		this.addRenderableWidget(this.fileField);

		y += ROW_HEIGHT;
		int half = (CONTENT_WIDTH - 4) / 2;
		this.addRenderableWidget(Button.builder(Component.translatable("text.panorama_capture.route.save"), b -> {
			syncDraftsToRoute();
			controller.save(this.minecraft, readFileBaseName());
		}).bounds(x, y, half, 20).build());

		Button loadButton = Button.builder(Component.translatable("text.panorama_capture.route.load"), b -> {
			controller.load(this.minecraft, readFileBaseName());
			refreshDraftsFromRoute();
			rebuildWidgets();
		}).bounds(x + half + 4, y, half, 20).build();
		addMutationButton(loadButton);
	}

	private void addMutationButton(Button button) {
		this.routeMutationButtons.add(button);
		this.addRenderableWidget(button);
	}

	private void switchPage(Page target) {
		if (page == target) {
			return;
		}
		updateDraftsFromFields();
		page = target;
		rebuildWidgets();
	}

	private void refreshControlStates() {
		boolean captureActive = controller.isRouteCaptureActive();
		boolean cameraOnly = controller.isCameraOnlyModeEnabled();
		boolean hasPoints = !controller.getRoute().points.isEmpty();
		int selectedIndex = controller.selectedRouteIndex();

		for (Button button : routeMutationButtons) {
			button.active = !captureActive;
		}

		if (recordButton != null) {
			recordButton.setMessage(recordLabel());
		}
		if (clearButton != null) {
			clearButton.setMessage(clearRouteLabel());
		}
		if (autoMoveButton != null) {
			autoMoveButton.setMessage(autoMoveLabel());
			autoMoveButton.active = !captureActive && !cameraOnly;
			cameraOnlyButton.setMessage(cameraOnlyLabel());
			cameraOnlyButton.active = !captureActive;
			cameraWarmupButton.setMessage(cameraWarmupLabel());
			cameraWarmupButton.active = !captureActive && cameraOnly;
			chunkWaitButton.setMessage(chunkWaitLabel());
			chunkWaitButton.active = !captureActive;
			chunkRadiusButton.setMessage(chunkRadiusLabel());
			chunkRadiusButton.active = !captureActive && controller.isChunkWaitEnabled();
			shaderSettleButton.setMessage(shaderSettleLabel());
			shaderSettleButton.active = !captureActive;
		}

		if (firstTargetButton != null) {
			firstTargetButton.active = !captureActive && selectedIndex > 0;
			previousTargetButton.active = !captureActive && selectedIndex > 0;
			nearestTargetButton.active = !captureActive && hasPoints;
			nextTargetButton.active = !captureActive
				&& selectedIndex >= 0
				&& selectedIndex < controller.getRoute().points.size() - 1;
			startFirstButton.active = !captureActive && hasPoints;
			startFromTargetButton.active = !captureActive && hasPoints;
			resumeSavedButton.active = !captureActive && controller.hasSavedProgress();
			resumeNearestButton.active = !captureActive && hasPoints;
			retryCurrentButton.active = captureActive && controller.isRouteCaptureBlocked();
			skipCurrentButton.active = captureActive && !PanoramaCaptureClient.CAPTURE.isCapturing();
			stopCaptureButton.active = captureActive;
		}
	}

	private void startCaptureAndClose(Runnable startAction) {
		syncDraftsToRoute();
		startAction.run();
		refreshControlStates();
		if (controller.isRouteCaptureActive() && this.minecraft != null) {
			this.minecraft.gui.setScreen(null);
		}
	}

	private Component recordLabel() {
		return Component.translatable(controller.isRecording()
			? "text.panorama_capture.route.record.stop"
			: "text.panorama_capture.route.record.start");
	}

	private Component autoMoveLabel() {
		return Component.translatable(controller.isAutoMoveEnabled()
			? "text.panorama_capture.route.auto_teleport.on"
			: "text.panorama_capture.route.auto_teleport.off");
	}

	private Component cameraOnlyLabel() {
		return Component.translatable(controller.isCameraOnlyModeEnabled()
			? "text.panorama_capture.route.camera_only.on"
			: "text.panorama_capture.route.camera_only.off");
	}

	private Component cameraWarmupLabel() {
		return Component.translatable(controller.isCameraOnlyWarmupEnabled()
			? "text.panorama_capture.route.camera_warmup.on"
			: "text.panorama_capture.route.camera_warmup.off");
	}

	private Component chunkWaitLabel() {
		return Component.translatable(controller.isChunkWaitEnabled()
			? "text.panorama_capture.route.chunk_wait.on"
			: "text.panorama_capture.route.chunk_wait.off");
	}

	private Component chunkRadiusLabel() {
		return Component.translatable("text.panorama_capture.route.chunk_radius", controller.chunkWaitRequestedRadius());
	}

	private Component clearRouteLabel() {
		return Component.translatable(System.currentTimeMillis() <= clearConfirmUntilMs
			? "text.panorama_capture.route.clear.confirm"
			: "text.panorama_capture.route.clear");
	}

	private Component shaderSettleLabel() {
		int level = PanoramaCaptureClient.CONFIG.get().sanitized().routeShaderSettleLevel;
		return Component.translatable("text.panorama_capture.route.shader_settle",
			Component.translatable("text.panorama_capture.route.shader_settle.level." + level));
	}

	private void cycleShaderSettleLevel() {
		PanoramaConfig config = new PanoramaConfig(PanoramaCaptureClient.CONFIG.get());
		config.routeShaderSettleLevel = (config.routeShaderSettleLevel + 1) % 4;
		PanoramaCaptureClient.CONFIG.set(config);
		PanoramaCaptureClient.CONFIG.save();
	}

	private void updateDraftsFromFields() {
		if (spacingField != null) {
			spacingDraft = spacingField.getValue();
		}
		if (fileField != null) {
			fileNameDraft = fileField.getValue();
		}
	}

	private void refreshDraftsFromRoute() {
		spacingDraft = String.valueOf(controller.getRoute().spacingBlocks);
		String routeName = controller.getRoute().name;
		fileNameDraft = routeName == null || routeName.isBlank() ? "route" : routeName;
	}

	private void syncDraftsToRoute() {
		updateDraftsFromFields();
		controller.getRoute().spacingBlocks = readSpacing();
		controller.getRoute().name = readFileBaseName();
	}

	private double readSpacing() {
		try {
			double value = Double.parseDouble(spacingDraft.trim());
			if (Double.isFinite(value) && value >= 1.0) {
				return value;
			}
		} catch (NumberFormatException ignored) {
		}
		return Math.max(1.0, controller.getRoute().spacingBlocks);
	}

	private boolean isSpacingValid() {
		try {
			double value = Double.parseDouble(spacingDraft.trim());
			return Double.isFinite(value) && value >= 1.0;
		} catch (NumberFormatException ignored) {
			return false;
		}
	}

	private void updateSpacingFieldColor() {
		if (spacingField != null) {
			spacingField.setTextColor(isSpacingValid() ? 0xE0E0E0 : 0xFF5555);
		}
	}

	private String readFileBaseName() {
		String name = fileNameDraft.trim();
		return name.isEmpty() ? "route" : name;
	}

	private void resetWidgetReferences() {
		spacingField = null;
		fileField = null;
		autoMoveButton = null;
		cameraOnlyButton = null;
		cameraWarmupButton = null;
		chunkWaitButton = null;
		chunkRadiusButton = null;
		shaderSettleButton = null;
		recordButton = null;
		clearButton = null;
		firstTargetButton = null;
		previousTargetButton = null;
		nearestTargetButton = null;
		nextTargetButton = null;
		startFirstButton = null;
		startFromTargetButton = null;
		resumeSavedButton = null;
		resumeNearestButton = null;
		retryCurrentButton = null;
		skipCurrentButton = null;
		stopCaptureButton = null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		refreshTicks++;
		if (refreshTicks % 10 == 0) {
			refreshControlStates();
		}
	}

	@Override
	public void onClose() {
		syncDraftsToRoute();
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);

		int x = (this.width - CONTENT_WIDTH) / 2;
		int contentY = 52;
		context.centeredText(this.font, this.title, this.width / 2, 8, 0xFFFFFF);

		if (page == Page.RECORD) {
			context.text(this.font, Component.translatable("text.panorama_capture.route.spacing.label"), x, contentY + 6, 0xA0A0A0);
		} else if (page == Page.CAPTURE) {
			context.text(this.font, controller.selectedRouteStatusText(), x, contentY + 6, 0xFFFFFF);
			Component progress = controller.routeCaptureProgressText();
			Component status = controller.routeCaptureStatusText();
			context.text(this.font, Component.literal(this.font.plainSubstrByWidth(progress.getString(), CONTENT_WIDTH)), x, contentY + 18, 0xA0FFA0);
			context.text(this.font, Component.literal(this.font.plainSubstrByWidth(status.getString(), CONTENT_WIDTH)), x, contentY + 30, 0xFFFFFF);
		} else if (page == Page.FILE) {
			context.text(this.font, Component.translatable("text.panorama_capture.route.file.label"), x, contentY + 6, 0xA0A0A0);
			String path = PanoramaRouteIO.routesDir().toString();
			context.text(this.font, Component.translatable("text.panorama_capture.route.directory"), x, contentY + ROW_HEIGHT * 2 + 4, 0xA0A0A0);
			context.text(this.font, Component.literal(this.font.plainSubstrByWidth(path, CONTENT_WIDTH)), x, contentY + ROW_HEIGHT * 2 + 16, 0xFFFFFF);
		}

		int points = controller.getRoute().points.size();
		Component pointsLabel = Component.translatable("text.panorama_capture.route.points", points);
		if (controller.isRecording()) {
			pointsLabel = pointsLabel.copy().withStyle(ChatFormatting.RED);
		} else if (controller.isRouteCaptureActive()) {
			pointsLabel = pointsLabel.copy().withStyle(ChatFormatting.GREEN);
		}
		if (page != Page.CAPTURE) {
			context.text(this.font, pointsLabel, x, this.height - 36, 0xFFFFFF);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		context.fill(0, 0, this.width, this.height, 0xAA000000);
	}
}
