package app.clipstudio.mobile;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import org.junit.Test;

public class DraftTest {
    private static Draft.Job job(int next, List<Highlight.Pick> picks) {
        return new Draft.Job("content://video/1", "My video", "batch-1", "My video", "Big moment",
            20, 3, next, true, 2, true, false, "Vosk English",
            picks);
    }

    @Test public void savedJobComesBack() throws Exception {
        File folder = Files.createTempDirectory("draft").toFile();
        File file = new File(folder, "draft.txt");
        Draft.Job saved = job(1, List.of(new Highlight.Pick(12000, "Moment detected • audio peak"), new Highlight.Pick(40000, "Evenly spaced segment")));
        Draft.save(file, saved);
        Draft.Job loaded = Draft.load(file);
        assertNotNull(loaded);
        assertEquals(saved.source(), loaded.source());
        assertEquals(saved.hook(), loaded.hook());
        assertEquals(1, loaded.next());
        assertEquals(3, loaded.total());
        assertTrue(loaded.captions());
        assertTrue(loaded.romanize());
        assertFalse(loaded.blur());
        assertEquals("Vosk English", loaded.model());
        assertEquals(2, loaded.picks().size());
        assertEquals(12000, loaded.picks().get(0).startMs());
        assertEquals("Evenly spaced segment", loaded.picks().get(1).reason());
    }

    @Test public void missingFileIsNoDraft() throws Exception {
        File folder = Files.createTempDirectory("draft").toFile();
        assertNull(Draft.load(new File(folder, "none.txt")));
    }

    @Test public void finishedJobIsNotResumable() throws Exception {
        File folder = Files.createTempDirectory("draft").toFile();
        File file = new File(folder, "draft.txt");
        Draft.save(file, job(3, List.of(new Highlight.Pick(0, "Opening segment"))));
        assertNull(Draft.load(file));
    }

    @Test public void clearedDraftIsGone() throws Exception {
        File folder = Files.createTempDirectory("draft").toFile();
        File file = new File(folder, "draft.txt");
        Draft.save(file, job(0, List.of(new Highlight.Pick(0, "Opening segment"))));
        Draft.clear(file);
        assertNull(Draft.load(file));
    }

    @Test public void brokenFileIsIgnored() throws Exception {
        File folder = Files.createTempDirectory("draft").toFile();
        File file = new File(folder, "draft.txt");
        Files.write(file.toPath(), "nonsense without fields\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertNull(Draft.load(file));
    }
}
