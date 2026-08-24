package kr.playcity.panorama.route;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.util.FabricLoaderCompat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class PanoramaRouteIO {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long MAX_ROUTE_FILE_BYTES = 8L * 1024L * 1024L;
	private static final int MAX_FILE_BASE_NAME_LENGTH = 96;
	private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
		"CON", "PRN", "AUX", "NUL",
		"COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
		"LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
	);

	private PanoramaRouteIO() {
	}

	public static Path routesDir() {
		return FabricLoaderCompat.getConfigDir().resolve("panorama_capture").resolve("routes");
	}

	public static Path routePath(String fileBaseName) {
		String safe = sanitizeFileBaseName(fileBaseName);
		return resolveWithinRoutes(safe + ".json");
	}

	public static Path checkpointPath(String fileBaseName) {
		String safe = sanitizeFileBaseName(fileBaseName);
		return resolveWithinRoutes(safe + ".progress.json");
	}

	public static void save(PanoramaRoute route, String fileBaseName) throws IOException {
		if (route == null) {
			throw new IOException("Route is missing");
		}
		try {
			route.normalize();
		} catch (IllegalArgumentException e) {
			throw new IOException("Route is invalid", e);
		}
		Path path = routePath(fileBaseName);
		Files.createDirectories(path.getParent());
		writeStringAtomically(path, GSON.toJson(route));
		PanoramaCaptureClient.LOGGER.info("Saved route: {}", path);
	}

	public static PanoramaRoute load(String fileBaseName) throws IOException {
		Path path = routePath(fileBaseName);
		validateReadableJson(path);
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			PanoramaRoute route = GSON.fromJson(reader, PanoramaRoute.class);
			if (route == null) {
				throw new IOException("Invalid route file: " + path);
			}
			route.normalize();
			return route;
		} catch (JsonParseException | IllegalArgumentException e) {
			throw new IOException("Invalid route file: " + path, e);
		}
	}

	public static void saveCheckpoint(PanoramaRouteCheckpoint checkpoint) throws IOException {
		if (checkpoint == null || checkpoint.routeName() == null || checkpoint.routeName().isBlank()) {
			throw new IOException("Route checkpoint is missing its route name");
		}
		Path path = checkpointPath(checkpoint.routeName());
		Files.createDirectories(path.getParent());
		writeStringAtomically(path, GSON.toJson(checkpoint));
	}

	public static Optional<PanoramaRouteCheckpoint> loadCheckpoint(String routeName) throws IOException {
		Path path = checkpointPath(routeName);
		if (!Files.isRegularFile(path)) {
			return Optional.empty();
		}
		validateReadableJson(path);
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			PanoramaRouteCheckpoint checkpoint = GSON.fromJson(reader, PanoramaRouteCheckpoint.class);
			if (checkpoint == null) {
				throw new IOException("Invalid route checkpoint: " + path);
			}
			return Optional.of(checkpoint);
		} catch (JsonParseException | IllegalArgumentException e) {
			throw new IOException("Invalid route checkpoint: " + path, e);
		}
	}

	public static void deleteCheckpoint(String routeName) throws IOException {
		Files.deleteIfExists(checkpointPath(routeName));
	}

	private static void writeStringAtomically(Path path, String content) throws IOException {
		Path temporary = Files.createTempFile(path.getParent(), path.getFileName() + ".", ".tmp");
		try {
			Files.writeString(temporary, content, StandardCharsets.UTF_8);
			try {
				Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException ignored) {
				Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			try {
				Files.deleteIfExists(temporary);
			} catch (IOException ignored) {
				// Cleanup must not hide the original write or move failure.
			}
		}
	}

	static String sanitizeFileBaseName(String input) {
		if (input == null) {
			return "route";
		}
		String trimmed = Normalizer.normalize(input.trim(), Normalizer.Form.NFKC);
		if (trimmed.isEmpty()) {
			return "route";
		}
		StringBuilder safe = new StringBuilder(Math.min(trimmed.length(), MAX_FILE_BASE_NAME_LENGTH));
		int appendedCodePoints = 0;
		for (int offset = 0; offset < trimmed.length() && appendedCodePoints < MAX_FILE_BASE_NAME_LENGTH;) {
			int codePoint = trimmed.codePointAt(offset);
			offset += Character.charCount(codePoint);
			if (Character.isISOControl(codePoint)
				|| Character.getType(codePoint) == Character.FORMAT
				|| "\\\\/:*?\"<>|".indexOf(codePoint) >= 0) {
				safe.append('_');
			} else {
				safe.appendCodePoint(codePoint);
			}
			appendedCodePoints++;
		}
		String sanitized = safe.toString().replaceAll("_+", "_").strip();
		while (sanitized.endsWith(".") || sanitized.endsWith(" ")) {
			sanitized = sanitized.substring(0, sanitized.length() - 1);
		}
		if (sanitized.isEmpty() || sanitized.equals(".") || sanitized.equals("..")) {
			return "route";
		}
		String deviceName = sanitized.split("\\.", 2)[0].toUpperCase(Locale.ROOT);
		if (WINDOWS_RESERVED_NAMES.contains(deviceName)) {
			sanitized = "route_" + sanitized;
		}
		return sanitized;
	}

	static Path resolveWithin(Path directory, String fileName) {
		Path normalizedDirectory = directory.toAbsolutePath().normalize();
		Path resolved = normalizedDirectory.resolve(fileName).normalize();
		if (!resolved.startsWith(normalizedDirectory)) {
			throw new IllegalArgumentException("Route file escapes the routes directory");
		}
		return resolved;
	}

	private static Path resolveWithinRoutes(String fileName) {
		return resolveWithin(routesDir(), fileName);
	}

	private static void validateReadableJson(Path path) throws IOException {
		if (!Files.isRegularFile(path)) {
			throw new IOException("Route file does not exist: " + path);
		}
		long size = Files.size(path);
		if (size > MAX_ROUTE_FILE_BYTES) {
			throw new IOException("Route file is too large: " + size + " bytes");
		}
	}
}
