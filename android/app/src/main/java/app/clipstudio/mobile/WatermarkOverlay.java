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
    private final Bitmap frame = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(frame);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    WatermarkOverlay(Bitmap mark) { this.mark = mark; }

    @Override public Bitmap getBitmap(long timeUs) {
        // A slow three-second bob, so the handle cannot simply be cropped out.
        int offset = (int) Math.round(Math.sin(timeUs / 1_000_000.0 * 2 * Math.PI / 3) * 40);
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        paint.setAlpha(230);
        canvas.drawBitmap(mark, 1080 - 60 - mark.getWidth(), 1920 - 60 - mark.getHeight() + offset, paint);
        return frame;
    }
}
