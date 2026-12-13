package app.clipstudio.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.BitmapOverlay;
import java.util.List;
import java.util.Locale;

@UnstableApi
final class CaptionOverlay extends BitmapOverlay {
    static final String[] STYLES = {"Viral Yellow", "Neon Cyan", "Modern Bold", "Minimal Clean"};
    private final List<Highlight.Word> words;
    private final int style;
    private final Bitmap bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(bitmap);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int last = -2;

    CaptionOverlay(List<Highlight.Word> words, int style) { this.words = words; this.style = style; }

    @Override public Bitmap getBitmap(long timeUs) {
        long timeMs = timeUs / 1000;
        int active = -1;
        for (int i = 0; i < words.size(); i++) {
            Highlight.Word word = words.get(i);
            if (word.startMs() <= timeMs && timeMs < word.endMs()) { active = i; break; }
            if (word.startMs() > timeMs) break;
        }
        if (active == last) return bitmap;
        last = active;
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        if (active < 0) return bitmap;
        String word = words.get(active).text();
        if (style != 3) word = word.toUpperCase(Locale.ROOT);
        paint.setTypeface(Typeface.create("sans-serif", style == 3 ? Typeface.NORMAL : Typeface.BOLD));
        paint.setTextSize(style == 3 ? 72 : 92);
        while (paint.measureText(word) > 1000 && paint.getTextSize() > 40) paint.setTextSize(paint.getTextSize() - 2);
        float width = paint.measureText(word), x = (1080 - width) / 2, y = 1370;
        if (style == 3) {
            paint.setColor(0xbb111827);paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(x - 22, y - paint.getTextSize() - 8, x + width + 22, y + 20, 12, 12, paint);
        } else {
            paint.setColor(Color.BLACK);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(10);paint.setStrokeJoin(Paint.Join.ROUND);canvas.drawText(word, x, y, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(style == 0 ? 0xffffe936 : style == 1 ? 0xff18e5ef : Color.WHITE);
        canvas.drawText(word, x, y, paint);
        return bitmap;
    }
}
