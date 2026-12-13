package app.clipstudio.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import java.io.InputStream;

/** Draws a logo or a line of text into a full 9:16 frame, so it covers every exported clip. */
final class Watermark {
    /** The frame with the watermark in its bottom-right corner, or null when there is nothing to draw. */
    static Bitmap frame(Context context, String text, Uri logo) {
        Bitmap image = null;
        if (logo != null) try (InputStream in = context.getContentResolver().openInputStream(logo)) {
            image = BitmapFactory.decodeStream(in);
        } catch (Exception ignored) {
            // A logo that cannot be read is skipped rather than failing the export.
        }
        boolean hasText = text != null && !text.trim().isEmpty();
        if (image == null && !hasText) return null;
        Bitmap frame = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (image != null) {
            int width = Math.min(420, image.getWidth() * 150 / Math.max(1, image.getHeight()));
            int height = Math.max(1, image.getHeight() * width / Math.max(1, image.getWidth()));
            paint.setAlpha(230);
            canvas.drawBitmap(image, null, new Rect(1080 - 60 - width, 1920 - 60 - height, 1080 - 60, 1920 - 60), paint);
            image.recycle();
        } else {
            String value = text.trim();
            paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            paint.setTextSize(50);
            while (paint.measureText(value) > 640 && paint.getTextSize() > 24) paint.setTextSize(paint.getTextSize() - 2);
            paint.setShadowLayer(12, 0, 3, 0x99000000);
            paint.setColor(Color.WHITE);
            canvas.drawText(value, 1080 - 60 - paint.measureText(value), 1920 - 80, paint);
        }
        return frame;
    }
}
