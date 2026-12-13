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

/** Draws a logo or a line of text into a full 9:16 frame, or returns the mark on its own for a moving watermark. */
final class Watermark {
    /** The logo or text on its own, already sized, or null when there is nothing to draw. */
    static Bitmap mark(Context context, String text, Uri logo) {
        Bitmap image = null;
        if (logo != null) try (InputStream in = context.getContentResolver().openInputStream(logo)) {
            image = BitmapFactory.decodeStream(in);
        } catch (Exception ignored) {
            // A logo that cannot be read is skipped rather than failing the export.
        }
        if (image != null) {
            int width = Math.min(420, image.getWidth() * 150 / Math.max(1, image.getHeight()));
            int height = Math.max(1, image.getHeight() * width / Math.max(1, image.getWidth()));
            Bitmap scaled = Bitmap.createScaledBitmap(image, width, height, true);
            if (scaled != image) image.recycle();
            return scaled;
        }
        if (text == null || text.trim().isEmpty()) return null;
        String value = text.trim();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        paint.setTextSize(50);
        while (paint.measureText(value) > 640 && paint.getTextSize() > 24) paint.setTextSize(paint.getTextSize() - 2);
        paint.setShadowLayer(12, 0, 3, 0x99000000);
        paint.setColor(Color.WHITE);
        Bitmap mark = Bitmap.createBitmap((int) Math.ceil(paint.measureText(value)) + 32, 96, Bitmap.Config.ARGB_8888);
        new Canvas(mark).drawText(value, 16, 70, paint);
        return mark;
    }

    /** The mark's top-left corner in a 1080x1920 frame: 0 top-left, 1 top-right, 2 bottom-left, 3 bottom-right. */
    static int[] corner(int placement,int width,int height) {
        int x = placement == 0 || placement == 2 ? 60 : 1080 - 60 - width;
        int y = placement == 1 || placement == 0 ? 60 : 1920 - 60 - height;
        return new int[]{x, y};
    }

    /** The frame with the watermark in its chosen corner, or null when there is nothing to draw. */
    static Bitmap frame(Context context, String text, Uri logo, int placement) {
        Bitmap mark = mark(context, text, logo);
        if (mark == null) return null;
        Bitmap frame = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setAlpha(230);
        int[] at = corner(placement, mark.getWidth(), mark.getHeight());
        canvas.drawBitmap(mark, at[0], at[1], paint);
        mark.recycle();
        return frame;
    }
}

