package kr.playcity.panorama.route;

import kr.playcity.panorama.PanoramaCaptureClient;
import kr.playcity.panorama.ui.PanoramaRouteScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;

public final class PanoramaRouteMarkerRenderer {
	private static final double MAX_MARKER_DISTANCE_SQ = 128.0 * 128.0;
	private static final int CAPTURE_COLOR = toArgb(0.25f, 1.00f, 0.25f, 0.90f);
	private static final int PASS_COLOR = toArgb(0.70f, 0.70f, 0.70f, 0.60f);
	private static final int SELECTED_COLOR = toArgb(0.20f, 0.75f, 1.00f, 0.95f);
	private static final int ACTIVE_COLOR = toArgb(1.00f, 0.75f, 0.20f, 0.95f);

	private PanoramaRouteMarkerRenderer() {
	}

	public static void renderLate(double cameraX, double cameraY, double cameraZ) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.level == null) {
			return;
		}
		if (PanoramaCaptureClient.CAPTURE.isCapturing()) {
			return;
		}

		PanoramaRouteController controller = PanoramaCaptureClient.ROUTE;
		PanoramaRoute route = controller.getRoute();
		if (route.points.isEmpty()) {
			return;
		}

		boolean shouldRender =
			controller.isRecording()
				|| controller.isRouteCaptureActive()
				|| client.gui.screen() instanceof PanoramaRouteScreen;
		if (!shouldRender) {
			return;
		}

		int total = route.points.size();
		int targetIndex = controller.selectedRouteIndex();
		boolean activeCapture = controller.isRouteCaptureActive();

		if (client.levelRenderer == null) {
			return;
		}

		try (var ignored = client.levelRenderer.collectPerFrameRenderThreadGizmos()) {
			for (int i = 0; i < total; i++) {
				PanoramaRoutePoint point = route.points.get(i);
				double dx = cameraX - point.x();
				double dy = cameraY - point.y();
				double dz = cameraZ - point.z();
				double distSq = dx * dx + dy * dy + dz * dz;
				if (distSq > MAX_MARKER_DISTANCE_SQ) {
					continue;
				}

				boolean isTarget = i == targetIndex;
				drawMarker(point, markerColor(point, isTarget, activeCapture), isTarget);
			}
		}
	}

	private static void drawMarker(PanoramaRoutePoint point, int color, boolean emphasized) {
		double half = emphasized ? 0.72 : 0.55;
		double innerHalf = emphasized ? 0.33 : 0.25;
		double baseY = point.y() + 0.20;
		AABB outer = new AABB(
			point.x() - half, baseY - half, point.z() - half,
			point.x() + half, baseY + half, point.z() + half
		);
		AABB inner = new AABB(
			point.x() - innerHalf, baseY - innerHalf, point.z() - innerHalf,
			point.x() + innerHalf, baseY + innerHalf, point.z() + innerHalf
		);

		Gizmos.cuboid(outer, GizmoStyle.strokeAndFill(color, 1.0f, 0x00000000));
		Gizmos.cuboid(inner, GizmoStyle.strokeAndFill(brighten(color), 1.0f, 0x00000000));
	}

	private static int markerColor(PanoramaRoutePoint point, boolean isTarget, boolean activeCapture) {
		if (isTarget) {
			return activeCapture ? ACTIVE_COLOR : SELECTED_COLOR;
		}
		return point.pass() ? PASS_COLOR : CAPTURE_COLOR;
	}

	private static int toArgb(float r, float g, float b, float alpha) {
		int ir = Math.round(Math.max(0.0f, Math.min(1.0f, r)) * 255.0f);
		int ig = Math.round(Math.max(0.0f, Math.min(1.0f, g)) * 255.0f);
		int ib = Math.round(Math.max(0.0f, Math.min(1.0f, b)) * 255.0f);
		int ia = Math.round(Math.max(0.0f, Math.min(1.0f, alpha)) * 255.0f);
		return (ia << 24) | (ir << 16) | (ig << 8) | ib;
	}

	private static int brighten(int argb) {
		int a = (argb >>> 24) & 0xFF;
		int r = Math.min(255, (((argb >>> 16) & 0xFF) * 6) / 5);
		int g = Math.min(255, (((argb >>> 8) & 0xFF) * 6) / 5);
		int b = Math.min(255, ((argb & 0xFF) * 6) / 5);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}
}
