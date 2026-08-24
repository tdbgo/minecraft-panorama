package kr.playcity.panorama.input;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.ui.PanoramaConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

public final class PanoramaKeybindings {
	private static final String LEGACY_CATEGORY = "key.categories.panorama_capture";
	private static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath("panorama_capture", "panorama");

	public static KeyMapping CAPTURE;
	public static KeyMapping OPEN_CONFIG;
	public static KeyMapping CANCEL;

	private PanoramaKeybindings() {
	}

	public static void initIfNeeded() {
		if (CAPTURE != null) {
			return;
		}

		// Default capture key: F8 (avoid common conflicts like player list / minimap bindings).
		CAPTURE = createKeyBinding("key.panorama_capture.capture", GLFW.GLFW_KEY_F8, LEGACY_CATEGORY);
		// O opens Minecraft's accessibility prompt in 26.2, so use an unclaimed function key.
		OPEN_CONFIG = createKeyBinding("key.panorama_capture.open_config", GLFW.GLFW_KEY_F7, LEGACY_CATEGORY);
		CANCEL = createKeyBinding("key.panorama_capture.cancel", GLFW.GLFW_KEY_C, LEGACY_CATEGORY);
	}

	public static void onClientTick(Minecraft client) {
		if (client == null) {
			return;
		}

		initIfNeeded();

		while (OPEN_CONFIG.consumeClick()) {
			openConfig(client);
		}

		while (CANCEL.consumeClick()) {
			if (isControlDown(client)) {
				// Cancel current capture session (if any)
				PanoramaCaptureClient.CAPTURE.requestCancel();
				// Stop route capture as well, so it doesn't immediately resume after canceling a capture.
				PanoramaCaptureClient.ROUTE.stopRouteCapture(client);
			}
		}

		while (CAPTURE.consumeClick()) {
			PanoramaCaptureClient.CAPTURE.startCapture();
		}
	}

	public static boolean isControlDown(Minecraft client) {
		if (client == null) {
			return false;
		}
		return InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_LEFT_CONTROL)
			|| InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_RIGHT_CONTROL);
	}

	private static void openConfig(Minecraft client) {
		if (client.level == null) {
			return;
		}

		Screen current = client.gui.screen();
		client.gui.setScreen(new PanoramaConfigScreen(current));
	}

	private static KeyMapping createKeyBinding(String translationKey, int defaultKeyCode, String category) {
		KeyMapping modern = createModernKeyBinding(translationKey, defaultKeyCode);
		if (modern != null) {
			return modern;
		}

		try {
			Constructor<KeyMapping> ctor = KeyMapping.class.getConstructor(String.class, int.class, String.class);
			return ctor.newInstance(translationKey, defaultKeyCode, category);
		} catch (ReflectiveOperationException ignored) {
		}

		try {
			Constructor<KeyMapping> ctor = KeyMapping.class.getConstructor(String.class, InputConstants.Type.class, int.class, String.class);
			return ctor.newInstance(translationKey, InputConstants.Type.KEYSYM, defaultKeyCode, category);
		} catch (ReflectiveOperationException ignored) {
		}

		try {
			InputConstants.Key key = InputConstants.Type.KEYSYM.getOrCreate(defaultKeyCode);
			Constructor<KeyMapping> ctor = KeyMapping.class.getConstructor(String.class, InputConstants.Key.class, String.class);
			return ctor.newInstance(translationKey, key, category);
		} catch (ReflectiveOperationException ignored) {
		}

		throw new RuntimeException("Unsupported KeyBinding constructor on this Minecraft version");
	}

	/**
	 * Newer Minecraft (>= 1.21.10) moved categories to a dedicated record and tweaked KeyBinding constructors.
	 * This method detects those constructors at runtime and instantiates a binding if possible.
	 */
	private static KeyMapping createModernKeyBinding(String translationKey, int defaultKeyCode) {
		for (Constructor<?> ctor : KeyMapping.class.getConstructors()) {
			Class<?>[] params = ctor.getParameterTypes();

			// (String, int, Category)
			if (params.length == 3 && params[0] == String.class && params[1] == int.class) {
				Object category = createCategory(params[2]);
				if (category != null) {
					try {
						return (KeyMapping) ctor.newInstance(translationKey, defaultKeyCode, category);
					} catch (ReflectiveOperationException ignored) {
						// try other constructors
					}
				}
			}

			// (String, KeyType, int, Category)
			if (params.length == 4 && params[0] == String.class && params[2] == int.class) {
				Object keyType = createKeyType(params[1]);
				Object category = createCategory(params[3]);
				if (keyType != null && category != null) {
					try {
						return (KeyMapping) ctor.newInstance(translationKey, keyType, defaultKeyCode, category);
					} catch (ReflectiveOperationException ignored) {
						// try other constructors
					}
				}
			}
		}

		return null;
	}

	private static Object createCategory(Class<?> categoryType) {
		// Legacy String category.
		if (categoryType == String.class) {
			return LEGACY_CATEGORY;
		}

		// New record taking Identifier (1.21.10+).
		try {
			Constructor<?> ctor = categoryType.getDeclaredConstructor(Identifier.class);
			ctor.setAccessible(true);
			return ctor.newInstance(CATEGORY_ID);
		} catch (ReflectiveOperationException ignored) {
		}

		// Static factory that accepts Identifier or String and returns the same type.
		for (Method method : categoryType.getDeclaredMethods()) {
			if (!Modifier.isStatic(method.getModifiers())) {
				continue;
			}

			if (!categoryType.isAssignableFrom(method.getReturnType()) || method.getParameterCount() != 1) {
				continue;
			}

			Class<?> argType = method.getParameterTypes()[0];
			Object arg;
			if (Identifier.class.isAssignableFrom(argType)) {
				arg = CATEGORY_ID;
			} else if (argType == String.class) {
				arg = CATEGORY_ID.toString();
			} else {
				continue;
			}

			try {
				method.setAccessible(true);
				return method.invoke(null, arg);
			} catch (ReflectiveOperationException ignored) {
				// try next method
			}
		}

		// Enum category (fallback to first constant).
		if (categoryType.isEnum()) {
			Object[] constants = categoryType.getEnumConstants();
			if (constants != null && constants.length > 0) {
				for (Object constant : constants) {
					if (constant instanceof Enum<?> e) {
						String name = e.name().toLowerCase(Locale.ROOT);
						if (name.contains("misc") || name.contains("gameplay")) {
							return constant;
						}
					}
				}

				return constants[0];
			}
		}

		return null;
	}

	private static Object createKeyType(Class<?> keyTypeClass) {
		if (InputConstants.Type.class.isAssignableFrom(keyTypeClass)) {
			return InputConstants.Type.KEYSYM;
		}

		// Enum fallback (e.g., obfuscated InputUtil.Type)
		if (keyTypeClass.isEnum()) {
			Object[] constants = keyTypeClass.getEnumConstants();
			if (constants != null && constants.length > 0) {
				for (Object constant : constants) {
					if (constant instanceof Enum<?> e) {
						String name = e.name().toLowerCase(Locale.ROOT);
						if (name.contains("key") || name.contains("keyboard") || name.contains("keysym")) {
							return constant;
						}
					}
				}

				return constants[0];
			}
		}

		return null;
	}
}
