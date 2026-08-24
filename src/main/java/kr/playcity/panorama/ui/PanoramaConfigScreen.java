package kr.playcity.panorama.ui;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.config.PanoramaConfig;
import kr.playcity.panorama.config.PanoramaImageFormat;
import kr.playcity.panorama.util.PanoramaPaths;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class PanoramaConfigScreen extends Screen {
	private static final int BUTTON_WIDTH = 220;
	private static final int ROW_HEIGHT = 24;
	private static final int FIELD_LABEL_WIDTH = 90;

	private final Screen parent;
	private final PanoramaConfig working;

	private CycleButton<Integer> coverageButton;
	private CycleButton<Integer> resolutionButton;
	private CycleButton<PanoramaImageFormat> formatButton;
	private CycleButton<Boolean> debugDumpFacesButton;

	private EditBox customWidthField;
	private EditBox jpgQualityField;
	private int customWidthFieldY;
	private int jpgQualityFieldY;

	public PanoramaConfigScreen(Screen parent) {
		super(Component.translatable("text.panorama_capture.menu.title"));
		this.parent = parent;
		this.working = new PanoramaConfig(PanoramaCaptureClient.CONFIG.get());
	}

	@Override
	protected void init() {
		int x = (this.width - BUTTON_WIDTH) / 2;
		int y = 40;

		this.coverageButton =
			CycleButton.<Integer>builder(
					value -> Component.translatable("text.panorama_capture.menu.coverage." + value),
					this.working.coverage
				)
				.withValues(360, 180)
				.withTooltip(_value -> Tooltip.create(Component.translatable("text.panorama_capture.menu.coverage")))
				.create(x, y, BUTTON_WIDTH, 20, Component.translatable("text.panorama_capture.menu.coverage"),
					(button, value) -> this.working.coverage = value);
		this.addRenderableWidget(this.coverageButton);

		y += ROW_HEIGHT;

		this.resolutionButton =
			CycleButton.<Integer>builder(
				this::resolutionLabel,
				isPreset(this.working.width) ? this.working.width : -1
			)
				.withValues(2048, 4096, 8192, -1)
				.withTooltip(_value -> Tooltip.create(Component.translatable("text.panorama_capture.menu.resolution")))
				.create(x, y, BUTTON_WIDTH, 20, Component.translatable("text.panorama_capture.menu.resolution"),
					(button, value) -> {
						if (value != -1) {
							this.working.width = value;
						}
						this.updateCustomEnabled();
					});
		this.addRenderableWidget(this.resolutionButton);

		y += ROW_HEIGHT;

		this.customWidthFieldY = y;
		this.customWidthField = new EditBox(
			this.font,
			x + FIELD_LABEL_WIDTH,
			y,
			BUTTON_WIDTH - FIELD_LABEL_WIDTH,
			20,
			Component.translatable("text.panorama_capture.menu.resolution.custom")
		);
		this.customWidthField.setValue(String.valueOf(this.working.width));
		this.customWidthField.setResponder(this::onCustomWidthChanged);
		this.addRenderableWidget(this.customWidthField);

		y += ROW_HEIGHT;

		this.formatButton =
			CycleButton.<PanoramaImageFormat>builder(format -> Component.literal(format.name()), this.working.format)
				.withValues(PanoramaImageFormat.values())
				.withTooltip(_value -> Tooltip.create(Component.translatable("text.panorama_capture.menu.format")))
				.create(x, y, BUTTON_WIDTH, 20, Component.translatable("text.panorama_capture.menu.format"),
					(button, value) -> {
						this.working.format = value;
						this.updateCustomEnabled();
					});
		this.addRenderableWidget(this.formatButton);

		y += ROW_HEIGHT;

		this.jpgQualityFieldY = y;
		this.jpgQualityField = new EditBox(
			this.font,
			x + FIELD_LABEL_WIDTH,
			y,
			BUTTON_WIDTH - FIELD_LABEL_WIDTH,
			20,
			Component.translatable("text.panorama_capture.menu.jpg_quality")
		);
		this.jpgQualityField.setValue(String.valueOf(this.working.jpgQuality));
		this.jpgQualityField.setResponder(this::onJpgQualityChanged);
		this.addRenderableWidget(this.jpgQualityField);

		y += ROW_HEIGHT;

		this.debugDumpFacesButton =
			CycleButton.<Boolean>builder(v -> v ? Component.translatable("options.on") : Component.translatable("options.off"), this.working.debugDumpCubemapFaces)
				.withValues(true, false)
				.withTooltip(_value -> Tooltip.create(Component.translatable("text.panorama_capture.menu.debug_dump_faces.tooltip")))
				.create(x, y, BUTTON_WIDTH, 20, Component.translatable("text.panorama_capture.menu.debug_dump_faces"),
					(button, value) -> this.working.debugDumpCubemapFaces = value);
		this.addRenderableWidget(this.debugDumpFacesButton);

		y += ROW_HEIGHT + 10;

		int halfWidth = (BUTTON_WIDTH - 4) / 2;
		this.addRenderableWidget(Button.builder(Component.translatable("text.panorama_capture.menu.start"), button -> {
			saveConfig();
			if (this.minecraft != null) {
				this.minecraft.gui.setScreen(null); // unpause
				PanoramaCaptureClient.CAPTURE.startCapture();
			}
		}).bounds(x, y, halfWidth, 20).build());

		this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> {
			saveConfig();
			this.onClose();
		}).bounds(x + halfWidth + 4, y, halfWidth, 20).build());

		y += ROW_HEIGHT;

		this.addRenderableWidget(Button.builder(Component.translatable("text.panorama_capture.route.title"), button -> {
			saveConfig();
			if (this.minecraft != null) {
				this.minecraft.gui.setScreen(new PanoramaRouteScreen(this));
			}
		}).bounds(x, y, BUTTON_WIDTH, 20).build());

		this.updateCustomEnabled();
	}

	private Component resolutionLabel(int value) {
		if (value == -1) {
			return Component.translatable("text.panorama_capture.menu.resolution.custom");
		}
		return Component.literal(value + "x" + (value / 2));
	}

	private static boolean isPreset(int width) {
		return width == 2048 || width == 4096 || width == 8192;
	}

	private void onCustomWidthChanged(String text) {
		if (!this.customWidthField.isFocused()) {
			return;
		}
		try {
			this.working.width = Integer.parseInt(text.trim());
		} catch (NumberFormatException ignored) {
		}
		updateInputColors();
	}

	private void onJpgQualityChanged(String text) {
		if (!this.jpgQualityField.isFocused()) {
			return;
		}
		try {
			this.working.jpgQuality = Integer.parseInt(text.trim());
		} catch (NumberFormatException ignored) {
		}
		updateInputColors();
	}

	private void updateCustomEnabled() {
		boolean isCustom = this.resolutionButton.getValue() == -1;
		this.customWidthField.setEditable(isCustom);
		this.customWidthField.setVisible(isCustom);

		boolean isJpg = this.working.format == PanoramaImageFormat.JPG;
		this.jpgQualityField.setEditable(isJpg);
		this.jpgQualityField.setVisible(isJpg);
		updateInputColors();
	}

	private void updateInputColors() {
		if (customWidthField != null) {
			customWidthField.setTextColor(isIntegerInRange(customWidthField.getValue(), 512, 16384, true)
				? 0xE0E0E0
				: 0xFF5555);
		}
		if (jpgQualityField != null) {
			jpgQualityField.setTextColor(isIntegerInRange(jpgQualityField.getValue(), 1, 100, false)
				? 0xE0E0E0
				: 0xFF5555);
		}
	}

	private static boolean isIntegerInRange(String text, int min, int max, boolean multipleOfFour) {
		try {
			int value = Integer.parseInt(text.trim());
			return value >= min && value <= max && (!multipleOfFour || value % 4 == 0);
		} catch (NumberFormatException ignored) {
			return false;
		}
	}

	private void saveConfig() {
		// Route options can be changed from a child screen while this screen keeps an older working copy.
		PanoramaConfig current = PanoramaCaptureClient.CONFIG.get();
		this.working.routeShaderSettleLevel = current.routeShaderSettleLevel;
		this.working.routeAutoTeleport = current.routeAutoTeleport;
		this.working.routeWaitForChunks = current.routeWaitForChunks;
		this.working.routeCameraOnly = current.routeCameraOnly;
		this.working.routeCameraWarmup = current.routeCameraWarmup;
		this.working.routeChunkRadius = current.routeChunkRadius;
		PanoramaCaptureClient.CONFIG.set(this.working);
		PanoramaCaptureClient.CONFIG.save();
		PanoramaCaptureClient.ROUTE.applyConfig(this.working);
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(parent);
		}
	}

	@Override
	public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		super.extractRenderState(context, mouseX, mouseY, delta);

		int x = (this.width - BUTTON_WIDTH) / 2;
		int y = 20;

		context.centeredText(this.font, this.title, this.width / 2, y, 0xFFFFFF);

		Component savePathLabel = Component.translatable("text.panorama_capture.menu.save_path");
		Component savePath = Component.literal(PanoramaPaths.panoramasDir().toString());
		if (this.customWidthField != null && this.customWidthField.visible) {
			context.text(this.font, Component.translatable("text.panorama_capture.menu.resolution.custom"), x, this.customWidthFieldY + 6, 0xA0A0A0);
		}
		if (this.jpgQualityField != null && this.jpgQualityField.visible) {
			context.text(this.font, Component.translatable("text.panorama_capture.menu.jpg_quality"), x, this.jpgQualityFieldY + 6, 0xA0A0A0);
		}
		context.text(this.font, savePathLabel, x, this.height - 50, 0xA0A0A0);
		context.text(this.font, Component.literal(this.font.plainSubstrByWidth(savePath.getString(), BUTTON_WIDTH)), x, this.height - 38, 0xFFFFFF);
	}

	@Override
	public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
		// Avoid in-game blur background, which can crash on some 1.21.x setups ("Can only blur once per frame").
		context.fill(0, 0, this.width, this.height, 0xAA000000);
	}
}
