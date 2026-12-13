package app.clipstudio.mobile;

/** The rewarded-ad stand-in: fifteen seconds, then the watermark can come off the clips. */
final class Ads {
    static final int SECONDS = 15;

    static boolean skippable(int elapsedSeconds) {
        return elapsedSeconds >= SECONDS;
    }

    static String countdown(int elapsedSeconds) {
        int left = Math.max(0, SECONDS - elapsedSeconds);
        return left == 0 ? "The watermark can come off now" : "Remove the watermark in " + left + "s";
    }
}
