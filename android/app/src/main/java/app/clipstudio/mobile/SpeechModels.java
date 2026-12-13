package app.clipstudio.mobile;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.net.ssl.HttpsURLConnection;

final class SpeechModels {
    record Spec(String name, String size, String detail, String id) {}
    static final Spec[] ALL = {
        new Spec("Vosk Indian English (Fast)", "36 MB", "Lightweight Indian English recognition for Indian accents. Works offline after download.", "vosk-model-small-en-in-0.4"),
        new Spec("Vosk Hindi", "42 MB", "Offline Hindi speech recognition in Devanagari.", "vosk-model-small-hi-0.22"),
        new Spec("Vosk Global English", "40 MB", "Lightweight English speech recognition for international videos.", "vosk-model-small-en-us-0.15")
    };

    static File path(Context context, Spec model) { return new File(context.getFilesDir(), "speech/" + model.id); }
    static boolean installed(Context context, Spec model) { return new File(path(context, model), "am/final.mdl").isFile(); }

    static void install(Context context, Spec model, IntConsumer progress) throws IOException {
        File target = path(context, model), parent = target.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Couldn't create model storage.");
        File archive = new File(parent, model.id + ".zip");
        File staging = new File(parent, model.id + ".partial");
        clear(staging);
        boolean packed = false;
        try {
            long have = archive.isFile() ? archive.length() : 0;
            HttpsURLConnection connection = (HttpsURLConnection) new URL("https://alphacephei.com/vosk/models/" + model.id + ".zip").openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            if (have > 0) connection.setRequestProperty("Range", "bytes=" + have + "-");
            connection.connect();
            int code = connection.getResponseCode();
            if (code >= 400) throw new IOException("The model server answered HTTP " + code + ".");
            boolean resume = code == 206 && have > 0;
            if (!resume) { archive.delete(); have = 0; }
            long size = connection.getContentLengthLong() + have, total = have;
            try (var in = connection.getInputStream(); var out = new FileOutputStream(archive, resume)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > 90_000_000) throw new IOException("Model download is larger than expected.");
                    out.write(buf, 0, n);
                    if (size > 0) progress.accept((int)Math.min(95, total * 95 / size));
                }
            } finally { connection.disconnect(); }
            if (have > 0 && total <= have) throw new IOException("The download stopped early; run it again to continue.");
            try (ZipInputStream zip = new ZipInputStream(new java.io.FileInputStream(archive))) {
                long extracted = 0;
                byte[] buf = new byte[32768];
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (!entry.getName().startsWith(model.id + "/")) throw new IOException("Unexpected model archive layout.");
                    File output = new File(staging, entry.getName().substring(model.id.length() + 1));
                    if (!output.getCanonicalPath().startsWith(staging.getCanonicalPath() + File.separator) && !output.equals(staging)) throw new IOException("Invalid model archive path.");
                    File folder = entry.isDirectory() ? output : output.getParentFile();
                    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Couldn't unpack the model.");
                    if (!entry.isDirectory()) try (var out = new FileOutputStream(output)) {
                        int n;
                        while ((n = zip.read(buf)) != -1) {
                            extracted += n;
                            if (extracted > 256_000_000) throw new IOException("Unpacked model is too large.");
                            out.write(buf, 0, n);
                        }
                    }
                }
            }
            if (!new File(staging, "am/final.mdl").isFile()) throw new IOException("The download did not contain a speech model.");
            clear(target);
            if (!staging.renameTo(target)) throw new IOException("Couldn't install the model.");
            packed = true;
            progress.accept(100);
        } finally {
            if (packed) archive.delete();
            clear(staging);
        }
    }

    static void clear(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) clear(child);
        file.delete();
    }
}
