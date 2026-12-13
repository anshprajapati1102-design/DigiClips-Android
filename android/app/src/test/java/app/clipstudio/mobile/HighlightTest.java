package app.clipstudio.mobile;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

public class HighlightTest {
    private static Highlight.Signal signal(double[] loudness, double[] jumps) {
        return new Highlight.Signal(loudness, jumps);
    }
    private static double[] flat(int seconds, double value) {
        double[] values = new double[seconds];
        java.util.Arrays.fill(values, value);
        return values;
    }

    @Test public void quietAudioFallsBackToStart() {
        assertEquals(0, Highlight.choose(signal(flat(60, 0), flat(60, 0)), 60000, 10000).startMs());
    }

    @Test public void chosenStartStaysInsideSource() {
        double[] loud = {0.01, 0.01, 0.9, 0.01};
        var pick = Highlight.choose(signal(loud, loud.clone()), 4000, 2000);
        assertTrue(pick.startMs() >= 0 && pick.startMs() <= 2000);
    }

    @Test public void loudBurstIsPickedNearIt() {
        double[] loud = flat(40, 0.02);
        double[] jump = flat(40, 0.01);
        for (int i = 20; i < 24; i++) { loud[i] = 0.5; jump[i] = 0.3; }
        var pick = Highlight.choose(signal(loud, jump), 40000, 8000);
        assertTrue("start " + pick.startMs(), pick.startMs() >= 12000 && pick.startMs() <= 20000);
    }

    @Test public void burstScoresHigherThanSteadyAudio() {
        double[] loud = flat(30, 0.05);
        double[] jump = flat(30, 0.02);
        loud[15] = 0.6; jump[15] = 0.4;
        double[] scores = Highlight.scores(signal(loud, jump));
        assertTrue(scores[15] > scores[5]);
    }

    @Test public void quietVideoScoresOnItsOwnScale() {
        double[] loud = flat(30, 0.002), jump = flat(30, 0.001);
        loud[10] = 0.02;
        double[] scores = Highlight.scores(signal(loud, jump));
        assertTrue(scores[10] > scores[3]);
    }

    @Test public void strongOnlyLeavesOutFillerClips() {
        double[] loud = flat(60, 0.02), jump = flat(60, 0.01);
        loud[10] = 0.6;
        List<Highlight.Pick> picks = Highlight.chooseMany(signal(loud, jump), 60000, 10000, 3, false);
        assertEquals(1, picks.size());
    }

    @Test public void manyPicksDoNotOverlap() {
        double[] loud = flat(60, 0.02), jump = flat(60, 0.01);
        loud[10] = 0.6; loud[40] = 0.6;
        List<Highlight.Pick> picks = Highlight.chooseMany(signal(loud, jump), 60000, 10000, 3);
        assertEquals(3, picks.size());
        for (int i = 0; i < picks.size(); i++)
            for (int j = i + 1; j < picks.size(); j++)
                assertTrue(Math.abs(picks.get(i).startMs() - picks.get(j).startMs()) >= 10000);
    }
}
