package kr.playcity.panorama.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.util.FabricLoaderCompat;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class PanoramaConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private PanoramaConfig config = new PanoramaConfig();

	public PanoramaConfig get() {
		return config;
	}

	public void set(PanoramaConfig config) {
		this.config = config.sanitized();
	}

	public void load() {
		Path configPath = configPath();
		if (!Files.exists(configPath)) {
			save();
			return;
		}

		try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
			PanoramaConfig loaded = GSON.fromJson(reader, PanoramaConfig.class);
			if (loaded != null) {
				set(loaded);
			}
		} catch (JsonSyntaxException | IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to load config: {}", configPath, e);
		}
	}

	public void save() {
		Path configPath = configPath();
		Path temporary = null;
		try {
			Files.createDirectories(configPath.getParent());
			temporary = Files.createTempFile(configPath.getParent(), configPath.getFileName() + ".", ".tmp");
			Files.writeString(temporary, GSON.toJson(config.sanitized()), StandardCharsets.UTF_8);
			try {
				Files.move(temporary, configPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException ignored) {
				Files.move(temporary, configPath, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			PanoramaCaptureClient.LOGGER.warn("Failed to save config: {}", configPath, e);
		} finally {
			try {
				if (temporary != null) {
					Files.deleteIfExists(temporary);
				}
			} catch (IOException ignored) {
			}
		}
	}

	private static Path configPath() {
		return FabricLoaderCompat.getConfigDir().resolve("panorama_capture.json");
	}
}
