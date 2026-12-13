package app.clipstudio.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.BitmapOverlay;

/** Draws the watermark into each frame, bobbing up and down like the reference app's moving handle. */
@UnstableApi
final class WatermarkOverlay extends BitmapOverlay {
    private final Bitmap mark;
    private final int placement;
    private final Bitmap frame = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(frame);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    WatermarkOverlay(Bitmap mark, int placement) { this.mark = mark; this.placement = placement; }

    @Override public Bitmap getBitmap(long timeUs) {
        // A slow three-second bob, so the handle cannot simply be cropped out.
        int offset = (int) Math.round(Math.sin(timeUs / 1_000_000.0 * 2 * Math.PI / 3) * 40);
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        paint.setAlpha(230);
        int[] at = Watermark.corner(placement, mark.getWidth(), mark.getHeight());
        canvas.drawBitmap(mark, at[0], at[1] + offset, paint);
        return frame;
    }
}
