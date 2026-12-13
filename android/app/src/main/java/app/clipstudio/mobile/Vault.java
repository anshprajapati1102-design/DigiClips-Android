package app.clipstudio.mobile;

import android.content.Context;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.json.JSONObject;

final class Vault {
    record Clip(String id, String source, String title, String creator, long created, long duration, String reason) {}
    final File folder;
    private final Context context;

    Vault(Context context) {
        this.context = context;
        folder = new File(context.getFilesDir(), "clips");
        folder.mkdirs();
    }

    File video(String id) { return new File(folder, id + ".mp4"); }
    File image(String id) { return new File(folder, id + ".jpg"); }
    private File info(String id) { return new File(folder, id + ".json"); }

    void add(Clip clip) throws Exception {
        try (MediaMetadataRetriever reader = new MediaMetadataRetriever()) {
            reader.setDataSource(video(clip.id).getAbsolutePath());
            Bitmap bitmap = reader.getScaledFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 144, 256);
            if (bitmap != null) {
                try (var out = Files.newOutputStream(image(clip.id).toPath())) { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out); }
                finally { bitmap.recycle(); }
            }
        } catch (Exception ignored) { image(clip.id).delete(); }
        var json = new JSONObject().put("id", clip.id).put("source", clip.source).put("title", clip.title)
            .put("creator", clip.creator).put("created", clip.created).put("duration", clip.duration).put("reason", clip.reason);
        File temp = File.createTempFile("clip-", ".pending", folder);
        try {
            Files.write(temp.toPath(), json.toString().getBytes(StandardCharsets.UTF_8));
            if (!temp.renameTo(info(clip.id))) throw new IOException("Couldn't save the clip in the vault.");
        } finally { temp.delete(); }
    }

    /** Gives a clip a new title without touching its video or thumbnail. */
    void rename(Clip clip, String title) throws Exception {
        var json = new JSONObject().put("id", clip.id).put("source", clip.source).put("title", title)
            .put("creator", clip.creator).put("created", clip.created).put("duration", clip.duration).put("reason", clip.reason);
        File temp = File.createTempFile("clip-", ".pending", folder);
        try {
            Files.write(temp.toPath(), json.toString().getBytes(StandardCharsets.UTF_8));
            if (!temp.renameTo(info(clip.id()))) throw new IOException("Couldn't rename the clip.");
        } finally { temp.delete(); }
    }

    List<Clip> all() {
        File[] rows = folder.listFiles((dir, name) -> name.endsWith(".json"));
        List<Clip> clips = new ArrayList<>();
        if (rows == null) return clips;
        for (File row : rows) try {
            var j = new JSONObject(new String(Files.readAllBytes(row.toPath()), StandardCharsets.UTF_8));
            String id = j.getString("id");
            if (!id.matches("[a-zA-Z0-9-]+") || !video(id).isFile()) continue;
            clips.add(new Clip(id, j.getString("source"), j.getString("title"), j.getString("creator"), j.getLong("created"), j.getLong("duration"), j.getString("reason")));
        } catch (Exception ignored) {}
        clips.sort(Comparator.comparingLong(Clip::created).reversed());
        return clips;
    }

    void delete(Clip clip) {
        for (File file : Arrays.asList(info(clip.id), image(clip.id), video(clip.id))) file.delete();
    }

    void gallery(Clip clip) throws Exception {
        var resolver = context.getContentResolver();
        var values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, "DigiClips-" + clip.created + ".mp4");
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DigiClips");
        values.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Couldn't create a Gallery entry.");
        try {
            try (var out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IOException("Couldn't open Gallery storage.");
                Files.copy(video(clip.id).toPath(), out);
            }
            values.clear();
            values.put(MediaStore.Video.Media.IS_PENDING, 0);
            if (resolver.update(uri, values, null, null) != 1) throw new IOException("Couldn't finish saving to Gallery.");
        } catch (Exception error) { resolver.delete(uri, null, null); throw error; }
    }
}
