package app.clipstudio.mobile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class Highlight {
    record Pick(long startMs, String reason) {}
    record Word(String text, long startMs, long endMs) {}
    /** Per-second measurements: how loud the audio is, and how much it jumps (laughter, applause, shouting). */
    record Signal(double[] loudness, double[] transients) {
        int seconds() { return Math.min(loudness.length, transients.length); }
    }

    private static final double MIN_SCORE = 1.5;

    /** Shifts and scales values by median and median absolute deviation, so quiet and loud videos score alike. */
    static double[] scaled(double[] values) {
        int n = values.length;
        if (n == 0) return new double[0];
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        double median = sorted[n / 2];
        double[] deviations = new double[n];
        for (int i = 0; i < n; i++) deviations[i] = Math.abs(values[i] - median);
        Arrays.sort(deviations);
        double spread = deviations[n / 2] * 1.4826;
        // When more than half the values are identical the deviation is 0; scale by the range instead.
        if (spread < 1e-6) spread = Math.max(1e-6, (sorted[n - 1] - median) / 3);
        double[] result = new double[n];
        for (int i = 0; i < n; i++) result[i] = (values[i] - median) / spread;
        return result;
    }

    /** Scores each second by how far loudness and transients climb above the preceding ten seconds. */
    static double[] scores(Signal signal) {
        int n = signal.seconds();
        double[] loud = scaled(Arrays.copyOf(signal.loudness(), n));
        double[] sharp = scaled(Arrays.copyOf(signal.transients(), n));
        double[] score = new double[n];
        for (int i = 0; i < n; i++) {
            double before = 0, beforeSharp = 0;
            int count = Math.min(i, 10);
            for (int j = i - count; j < i; j++) { before += loud[j]; beforeSharp += sharp[j]; }
            if (count > 0) { before /= count; beforeSharp /= count; }
            score[i] = Math.max(0, loud[i] - before) * 0.5 + Math.max(0, sharp[i] - beforeSharp) * 0.5 + Math.max(0, loud[i]) * 0.15;
        }
        return score;
    }

    static Pick choose(Signal signal, long duration, long clipLength) {
        return choose(scores(signal), duration, clipLength);
    }

    private static Pick choose(double[] score, long duration, long clipLength) {
        int n = score.length;
        if (n < 3 || duration <= clipLength) return new Pick(0, "Opening segment");
        double best = MIN_SCORE;
        int peak = -1;
        for (int i = 1; i < n; i++) {
            if (i * 1000L + clipLength / 2 > duration) break;
            if (score[i] > best) { best = score[i]; peak = i; }
        }
        if (peak < 0) return new Pick(0, "No strong moment found • opening segment");
        long start = Math.max(0, Math.min(duration - clipLength, peak * 1000L - clipLength * 2 / 5));
        return new Pick(start, String.format(Locale.US, "Moment detected • audio and reaction peak (score %.1f)", best));
    }

    /** Picks the strongest separate moments; with fill, pads any shortfall with evenly spaced segments. */
    static List<Pick> chooseMany(Signal signal, long duration, long clipLength, int count) {
        return chooseMany(signal, duration, clipLength, count, true);
    }
    static List<Pick> chooseMany(Signal signal, long duration, long clipLength, int count, boolean fill) {
        double[] working = scores(signal);
        List<Pick> picks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Pick candidate = choose(working, duration, clipLength);
            long start = candidate.startMs();
            boolean overlap = false;
            for (Pick pick : picks) if (Math.abs(pick.startMs() - start) < clipLength) overlap = true;
            if (overlap) break;
            picks.add(candidate);
            long from = start / 1000, to = from + clipLength / 1000;
            for (long second = from; second <= to && second < working.length; second++) working[(int) second] = 0;
        }
        for (long position = 0; fill && picks.size() < count && position + clipLength <= duration; position += clipLength) {
            boolean free = true;
            for (Pick pick : picks) if (Math.abs(pick.startMs() - position) < clipLength) free = false;
            if (free) picks.add(new Pick(position, "Evenly spaced segment"));
        }
        return picks;
    }

    static List<Word> shifted(List<Word> words, long start, long length) {
        List<Word> result = new ArrayList<>();
        for (Word w : words) {
            long from = Math.max(0, w.startMs - start);
            long to = Math.min(length, w.endMs - start);
            if (to > from) result.add(new Word(w.text, from, to));
        }
        return result;
    }
}
