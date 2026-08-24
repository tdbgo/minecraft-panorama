package kr.playcity.panorama.util;

import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;

public final class FabricLoaderCompat {
	private FabricLoaderCompat() {
	}

	public static Path getConfigDir() {
		Path configDir = invokePathMethod("getConfigDir");
		if (configDir != null) {
			return configDir;
		}

		Path legacy = invokeFileMethodAsPath("getConfigDirectory");
		if (legacy != null) {
			return legacy;
		}

		Path gameDir = getGameDir();
		return gameDir.resolve("config");
	}

	public static Path getGameDir() {
		Path gameDir = invokePathMethod("getGameDir");
		if (gameDir != null) {
			return gameDir;
		}

		Path legacy = invokeFileMethodAsPath("getGameDirectory");
		if (legacy != null) {
			return legacy;
		}

		return Path.of(".");
	}

	public static String getModVersion(String modId) {
		try {
			return FabricLoader.getInstance()
				.getModContainer(modId)
				.map(container -> container.getMetadata().getVersion().getFriendlyString())
				.orElse("unknown");
		} catch (RuntimeException ignored) {
			return "unknown";
		}
	}

	private static Path invokePathMethod(String name) {
		Object loader = FabricLoader.getInstance();
		try {
			Method method = loader.getClass().getMethod(name);
			Object value = method.invoke(loader);
			return (value instanceof Path path) ? path : null;
		} catch (ReflectiveOperationException ignored) {
			return null;
		}
	}

	private static Path invokeFileMethodAsPath(String name) {
		Object loader = FabricLoader.getInstance();
		try {
			Method method = loader.getClass().getMethod(name);
			Object value = method.invoke(loader);
			if (value instanceof Path path) {
				return path;
			}
			if (value instanceof File file) {
				return file.toPath();
			}
			return null;
		} catch (ReflectiveOperationException ignored) {
			return null;
		}
	}
}
