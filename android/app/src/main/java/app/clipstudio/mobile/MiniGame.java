package app.clipstudio.mobile;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.util.Locale;
import java.util.Random;

/** Peak Hunt: tap when the sweeping marker crosses the glowing zone. Fits DigiClips' hunt for a video's moment. */
final class MiniGame extends View {
    interface Listener {
        /** Called after each tap: the new score, the round just played, and whether it was a hit. */
        void onRound(int score, int round, boolean hit);
        void onFinished(int score);
    }

    static final int ROUNDS = 8;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF(), zone = new RectF();
    private final Random random = new Random();
    private final Listener listener;
    private float marker, direction = 1, speed = .5f, zoneStart = .45f, zoneWidth = .12f;
    private int score, round = 1;
    private long lastFrame;
    private boolean running;
    private int flash;
    private boolean lastHit;

    MiniGame(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setBackgroundColor(0xfff7f7fb);
        setClickable(true);
        start();
    }

    void start() {
        score = 0;
        round = 1;
        marker = 0;
        direction = 1;
        speed = .5f;
        placeZone();
        running = true;
        lastFrame = 0;
        postInvalidateOnAnimation();
    }

    void stop() {
        running = false;
    }

    boolean playing() {
        return running;
    }

    private void placeZone() {
        zoneWidth = Math.max(.05f, .12f - round * .007f);
        zoneStart = .12f + random.nextFloat() * (.76f - zoneWidth);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth(), height = getHeight();
        float middle = height / 2f, bar = Math.min(width * .86f, 620f);
        float left = (width - bar) / 2f, top = middle - 26, bottom = middle + 26;
        track.set(left, top, left + bar, bottom);
        zone.set(left + zoneStart * bar, top - 18, left + (zoneStart + zoneWidth) * bar, bottom + 18);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffe9a8);
        canvas.drawRoundRect(zone, 26, 26, paint);
        paint.setColor(0xfff2f2fa);
        canvas.drawRoundRect(track, 26, 26, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        paint.setColor(0xffdedfe8);
        canvas.drawRoundRect(track, 26, 26, paint);

        float x = left + marker * bar;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(lastHit && flash > 0 ? 0xff10b981 : 0xff5b3ee8);
        canvas.drawRoundRect(new RectF(x - 7, top - 30, x + 7, bottom + 30), 7, 7, paint);

        paint.setColor(0xff6b6c7e);
        paint.setTextSize(34);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(String.format(Locale.US, "Round %d of %d", Math.min(round, ROUNDS), ROUNDS), width / 2f, middle - 110, paint);
        paint.setColor(0xff111827);
        paint.setTextSize(56);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        canvas.drawText(String.valueOf(score), width / 2f, middle + 150, paint);

        if (!running) return;
        long now = System.currentTimeMillis();
        if (lastFrame > 0) {
            float delta = Math.min(.05f, (now - lastFrame) / 1000f);
            marker += direction * speed * delta;
            if (marker > 1) { marker = 1; direction = -1; }
            if (marker < 0) { marker = 0; direction = 1; }
        }
        lastFrame = now;
        if (flash > 0) flash--;
        postInvalidateOnAnimation();
    }

    @Override public boolean performClick() {
        super.performClick();
        if (!running) return true;
        boolean hit = marker >= zoneStart && marker <= zoneStart + zoneWidth;
        lastHit = hit;
        flash = 6;
        if (hit) score += 100 + (round - 1) * 25;
        listener.onRound(score, round, hit);
        round++;
        speed = Math.min(2.2f, speed + .18f);
        if (round > ROUNDS) {
            running = false;
            listener.onFinished(score);
        } else {
            placeZone();
            marker = 0;
            direction = 1;
        }
        invalidate();
        return true;
    }
}
