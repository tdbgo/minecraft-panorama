package kr.playcity.panorama.util;

public final class PanoramaTime {
	private PanoramaTime() {
	}

	public static String toPTime(long timeOfDayTicks) {
		long dayTicks = Math.floorMod(timeOfDayTicks, 24000L);
		long minutesSinceSix = (dayTicks * 60L) / 1000L;

		int hour = (int) ((6 + (minutesSinceSix / 60L)) % 24L);
		int minute = (int) (minutesSinceSix % 60L);

		return String.format("%02d:%02d", hour, minute);
	}
}
