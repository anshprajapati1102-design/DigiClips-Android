package app.clipstudio.mobile;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A saved clip job, so the clips still to cut can be made after the app is closed. */
final class Draft {
    record Job(String source, String title, String batchId, String batchTitle, String hook,
               int seconds, int total, int next, boolean captions, int style, boolean romanize,
               boolean blur, String model, List<Highlight.Pick> picks) {}

    static void save(File file, Job job) throws IOException {
        StringBuilder text = new StringBuilder();
        line(text, "source", job.source());
        line(text, "title", job.title());
        line(text, "batchId", job.batchId());
        line(text, "batchTitle", job.batchTitle());
        line(text, "hook", job.hook());
        line(text, "seconds", String.valueOf(job.seconds()));
        line(text, "total", String.valueOf(job.total()));
        line(text, "next", String.valueOf(job.next()));
        line(text, "captions", String.valueOf(job.captions()));
        line(text, "style", String.valueOf(job.style()));
        line(text, "romanize", String.valueOf(job.romanize()));
        line(text, "blur", String.valueOf(job.blur()));
        line(text, "model", job.model());
        for (Highlight.Pick pick : job.picks()) text.append("pick=").append(pick.startMs()).append('\t').append(clean(pick.reason())).append('\n');
        File temp = new File(file.getParentFile(), file.getName() + ".pending");
        Files.write(temp.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
        if (!temp.renameTo(file)) {
            temp.delete();
            throw new IOException("Couldn't save the draft.");
        }
    }

    /** The saved job, or null when there is none or it cannot be used. */
    static Job load(File file) {
        if (!file.isFile()) return null;
        try {
            Map<String, String> values = new HashMap<>();
            List<Highlight.Pick> picks = new ArrayList<>();
            for (String row : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\n")) {
                int at = row.indexOf('=');
                if (at <= 0) continue;
                String key = row.substring(0, at), value = row.substring(at + 1);
                if (key.equals("pick")) {
                    int tab = value.indexOf('\t');
                    if (tab < 1) continue;
                    picks.add(new Highlight.Pick(Long.parseLong(value.substring(0, tab)), value.substring(tab + 1)));
                } else values.put(key, value);
            }
            String source = values.get("source");
            int total = Integer.parseInt(values.getOrDefault("total", "0"));
            int next = Integer.parseInt(values.getOrDefault("next", "0"));
            if (source == null || source.isEmpty() || picks.isEmpty() || total <= 0 || next < 0 || next >= total) return null;
            return new Job(source, values.getOrDefault("title", "Clip"), values.getOrDefault("batchId", ""),
                values.getOrDefault("batchTitle", "Clip"), values.getOrDefault("hook", ""),
                Math.max(1, Integer.parseInt(values.getOrDefault("seconds", "20"))), total, next,
                Boolean.parseBoolean(values.getOrDefault("captions", "false")),
                Math.max(0, Integer.parseInt(values.getOrDefault("style", "0"))),
                Boolean.parseBoolean(values.getOrDefault("romanize", "false")),
                Boolean.parseBoolean(values.getOrDefault("blur", "true")),
                values.getOrDefault("model", ""), picks);
        } catch (Exception error) {
            return null;
        }
    }

    static void clear(File file) {
        file.delete();
        new File(file.getParentFile(), file.getName() + ".pending").delete();
    }

    private static void line(StringBuilder text, String key, String value) {
        text.append(key).append('=').append(clean(value)).append('\n');
    }

    private static String clean(String value) {
        return value == null ? "" : value.replace('\n', ' ').replace('\r', ' ');
    }
}
