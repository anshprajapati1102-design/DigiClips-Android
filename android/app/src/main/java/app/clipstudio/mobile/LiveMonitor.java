package app.clipstudio.mobile;

import android.content.Context;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Records a Twitch or YouTube live stream and reports bursts of chat activity against a rolling baseline. */
final class LiveMonitor {
    record Spike(long dueAt, long startMs, int messages, double baseline) {}

    /** One page of YouTube chat: how many messages it added, and the token that fetches the next page. */
    record ChatPage(int messages, String next) {}

    interface Listener {
        void onStatus(String text);
        void onSpike(Spike spike);
        /** Called once when monitoring ends; reason is null when the app stopped it. */
        void onStopped(String reason);
    }

    static final String TWITCH = "twitch", YOUTUBE = "youtube";
    static final int BUCKET_SECONDS = 10, HISTORY = 30, MIN_MESSAGES = 8, MIN_ACTIVE_BUCKETS = 6;
    static final long COOLDOWN_MS = 60_000;
    static final double SIGMA = 2.5;
    /** Folder name, under the cache, for clips cut from a recording. */
    static final String SEGMENTS = "live-segments";
    private static final String IRC = "irc.chat.twitch.tv";
    private static final String AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
    private static final Pattern CHANNEL = Pattern.compile("^https://(?:www\\.|m\\.)?twitch\\.tv/([A-Za-z0-9_]{3,25})/?$");
    private static final Pattern[] YOUTUBE_ID = {
        Pattern.compile("^https?://(?:www\\.|m\\.|music\\.)?youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|live/|shorts/)([A-Za-z0-9_-]{11})"),
        Pattern.compile("^https?://(?:www\\.)?youtu\\.be/([A-Za-z0-9_-]{11})")
    };
    private static final Pattern PAGE_ID = Pattern.compile("\"videoId\":\"([A-Za-z0-9_-]{11})\"");
    private static final Pattern PAGE_KEY = Pattern.compile("\"INNERTUBE_API_KEY\":\"([^\"]+)\"");
    private static final Pattern PAGE_VERSION = Pattern.compile("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"");
    private static final Pattern PAGE_CONTINUATION = Pattern.compile("\"continuation\":\"([^\"]+)\"");
    /** The token that fetches the next page of chat, on a live or a replayed stream. */
    private static final Pattern CHAT_NEXT = Pattern.compile("\"(?:invalidationContinuationData|timedContinuationData|reloadContinuationData)\":\\{[^{}]*\"continuation\":\"([^\"]+)\"");
    private static final Pattern CHAT_TOP = Pattern.compile("\"continuation\":\"([^\"]+)\"");

    /** Returns the lowercase channel name of a Twitch channel link, or null. */
    static String channel(String link) {
        Matcher match = CHANNEL.matcher(link.trim());
        return match.matches() ? match.group(1).toLowerCase(Locale.ROOT) : null;
    }

    /** Returns the video id of a YouTube live link, or null when the link does not name one. */
    static String videoId(String link) {
        String trimmed = link.trim();
        for (Pattern pattern : YOUTUBE_ID) {
            Matcher match = pattern.matcher(trimmed);
            if (match.find()) return match.group(1);
        }
        return null;
    }

    /** Returns TWITCH, YOUTUBE, or null for a link this app cannot monitor. */
    static String site(String link) {
        if (channel(link) != null) return TWITCH;
        String host;
        try { host = java.net.URI.create(link.trim()).getHost(); }
        catch (Exception error) { return null; }
        if (host == null) return null;
        host = host.toLowerCase(Locale.ROOT);
        boolean youtube = host.equals("youtube.com") || host.endsWith(".youtube.com") || host.equals("youtu.be");
        return youtube ? YOUTUBE : null;
    }

    /** Finds the live video id on a YouTube channel or /live link; null when there is none. */
    static String videoIdFromPage(String link) {
        try {
            Matcher match = PAGE_ID.matcher(fetch(link.trim(), null, null));
            return match.find() ? match.group(1) : null;
        } catch (Exception error) {
            return null;
        }
    }

    static double mean(int[] history) {
        double sum = 0;
        for (int value : history) sum += value;
        return history.length == 0 ? 0 : sum / history.length;
    }

    /** A spike is a busy bucket well above a baseline built from enough active chat. */
    static boolean isSpike(int[] history, int count) {
        int active = 0;
        for (int value : history) if (value > 0) active++;
        if (active < MIN_ACTIVE_BUCKETS || count < MIN_MESSAGES) return false;
        double mu = mean(history), variance = 0;
        for (int value : history) variance += (value - mu) * (value - mu);
        double sd = Math.sqrt(variance / history.length);
        if (sd == 0) sd = 1;
        return count > mu + SIGMA * sd;
    }

    private final Context context;
    final String site;
    /** The Twitch channel name, or the YouTube video id. */
    final String channel;
    private final File folder;
    private final long beforeMs, afterMs, limitMs;
    private final Listener listener;
    private final String process = "live-" + UUID.randomUUID();
    private final Map<Long, Integer> counts = new ConcurrentHashMap<>();
    private final List<Spike> pending = new CopyOnWriteArrayList<>();
    private volatile boolean running, chatConnected;
    private volatile long startedAt;
    private volatile Socket socket;
    private Thread clock;

    LiveMonitor(Context context, String site, String channel, File folder, long beforeMs, long afterMs, long limitMs, Listener listener) {
        this.context = context;
        this.site = site;
        this.channel = channel;
        this.folder = folder;
        this.beforeMs = beforeMs;
        this.afterMs = afterMs;
        this.limitMs = limitMs;
        this.listener = listener;
    }

    /** What is being monitored: "twitch.tv/name" or "youtube.com/watch?v=id". */
    String display() {
        return TWITCH.equals(site) ? "twitch.tv/" + channel : "youtube.com/watch?v=" + channel;
    }

    private String streamLink() {
        return TWITCH.equals(site) ? "https://www.twitch.tv/" + channel : "https://www.youtube.com/watch?v=" + channel;
    }

    /** The stream recording so far: an MPEG-TS file that grows while monitoring runs. */
    File recording() {
        File[] files = folder.listFiles();
        File best = null;
        if (files != null) for (File file : files)
            if (file.isFile() && file.length() > 0 && !file.getName().endsWith(".ytdl") && (best == null || file.length() > best.length())) best = file;
        return best;
    }

    synchronized void start() {
        if (running) return;
        running = true;
        clock = new Thread(this::watch, "live-clock");
        new Thread(this::record, "live-recorder").start();
        new Thread(this::readChat, "live-chat").start();
        clock.start();
    }

    void stop(String reason, boolean flush) {
        synchronized (this) {
            if (!running) return;
            running = false;
        }
        try { YoutubeDL.getInstance().destroyProcessById(process); } catch (Exception ignored) {}
        killRemaining();
        Socket open = socket;
        if (open != null) try { open.close(); } catch (IOException ignored) {}
        if (clock != null && clock != Thread.currentThread()) clock.interrupt();
        if (flush) for (Spike spike : pending) if (pending.remove(spike)) listener.onSpike(spike);
        pending.clear();
        listener.onStopped(reason);
    }

    private void record() {
        try {
            YoutubeDL.getInstance().init(context);
            FFmpeg.getInstance().init(context);
            YoutubeDLRequest request = new YoutubeDLRequest(streamLink());
            request.addOption("--no-playlist");
            request.addOption("--no-part");
            request.addOption("--hls-use-mpegts");
            request.addOption("-f", TWITCH.equals(site) ? "best[height<=720]/best" : "best[height<=720][ext=mp4]/best[height<=720]/best");
            request.addOption("-o", new File(folder, "recording.%(ext)s").getAbsolutePath());
            YoutubeDL.getInstance().execute(request, process);
            stop("The stream ended or its recording stopped.", true);
        } catch (Exception error) {
            stop("Recording stopped: " + brief(error), true);
        }
    }

    private void readChat() {
        if (YOUTUBE.equals(site)) youtubeChat();
        else twitchChat();
    }

    /** Reads Twitch chat over the anonymous IRC connection, and reconnects when it drops. */
    private void twitchChat() {
        while (running) {
            try {
                Socket plain = new Socket();
                plain.connect(new InetSocketAddress(IRC, 6697), 15000);
                SSLSocket secure = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(plain, IRC, 6697, true);
                socket = secure;
                secure.setSoTimeout(400_000);
                secure.startHandshake();
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(IRC, secure.getSession()))
                    throw new IOException("Chat server certificate did not match.");
                Writer out = new OutputStreamWriter(secure.getOutputStream(), StandardCharsets.UTF_8);
                BufferedReader in = new BufferedReader(new InputStreamReader(secure.getInputStream(), StandardCharsets.UTF_8));
                out.write("PASS SCHMOOPIIE\r\nNICK justinfan" + (10000 + (int) (Math.random() * 89999)) + "\r\nJOIN #" + channel + "\r\n");
                out.flush();
                String line;
                while (running && (line = in.readLine()) != null) {
                    if (line.startsWith("PING")) { out.write("PONG" + line.substring(4) + "\r\n"); out.flush(); }
                    else if (line.contains(" PRIVMSG #")) counts.merge(System.currentTimeMillis() / 1000 / BUCKET_SECONDS, 1, Integer::sum);
                    else if (line.contains(" JOIN #" + channel)) chatConnected = true;
                    else if (line.contains("NOTICE") && line.toLowerCase(Locale.ROOT).contains("authentication failed")) {
                        stop("Twitch refused the anonymous chat connection, so chat spikes can't be detected.", true);
                        return;
                    }
                }
            } catch (Exception ignored) {
                // Reconnect below.
            } finally {
                chatConnected = false;
                Socket open = socket;
                if (open != null) try { open.close(); } catch (IOException ignored) {}
            }
            if (!running) return;
            try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
        }
    }

    /** Reads YouTube live chat by polling the page's own chat endpoint, and reconnects when it drops. */
    private void youtubeChat() {
        long backoff = 2000;
        while (running) {
            try {
                String page = fetch("https://www.youtube.com/live_chat?is_popout=1&v=" + channel, null, null);
                String key = first(PAGE_KEY, page), version = first(PAGE_VERSION, page), next = first(PAGE_CONTINUATION, page);
                backoff = 2000;
                if (key == null || next == null) {
                    stop("YouTube did not offer a chat for this video. Check that the stream is live and its chat is open.", true);
                    return;
                }
                chatConnected = true;
                while (running) {
                    ChatPage chat = parseChat(fetch("https://www.youtube.com/youtubei/v1/live_chat/get_live_chat?key=" + key,
                        "{\"context\":{\"client\":{\"clientName\":\"WEB\",\"clientVersion\":\"" + version + "\"}},\"continuation\":\"" + next + "\"}", "application/json"));
                    if (chat.messages() > 0) counts.merge(System.currentTimeMillis() / 1000 / BUCKET_SECONDS, chat.messages(), Integer::sum);
                    if (chat.next() == null) {
                        stop("YouTube chat ended, so more chat spikes can't be detected.", true);
                        return;
                    }
                    next = chat.next();
                    Thread.sleep(2000);
                }
            } catch (InterruptedException stopped) {
                return;
            } catch (Exception error) {
                chatConnected = false;
                if (!running) return;
                listener.onStatus("Chat connection lost; retrying…");
                try { Thread.sleep(backoff); } catch (InterruptedException stopped) { return; }
                backoff = Math.min(backoff * 2, 30_000);
            } finally {
                chatConnected = false;
            }
        }
    }

    /** Counts the messages on one page of YouTube chat and finds the token for the next page. */
    static ChatPage parseChat(String json) {
        int messages = 0;
        for (int at = json.indexOf("\"addChatItemAction\""); at >= 0; at = json.indexOf("\"addChatItemAction\"", at + 19)) messages++;
        String next = first(CHAT_NEXT, json);
        if (next == null) next = first(CHAT_TOP, json);
        return new ChatPage(messages, next);
    }

    private static String first(Pattern pattern, String text) {
        Matcher match = pattern.matcher(text);
        return match.find() ? match.group(1) : null;
    }

    /** GETs a page, or POSTs a body, and returns the text; fails on an error status. */
    private static String fetch(String url, String body, String type) throws IOException {
        if (!url.startsWith("https://")) throw new IOException("Only https pages are read.");
        HttpsURLConnection connection = (HttpsURLConnection) new java.net.URL(url).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent", AGENT);
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        if (body != null) {
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", type == null ? "application/json" : type);
            try (java.io.OutputStream out = connection.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = connection.getResponseCode();
        java.io.InputStream input = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
        if (input == null) throw new IOException("The server answered HTTP " + code + ".");
        String text;
        try (java.io.InputStream stream = input) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                bytes.write(buffer, 0, n);
                if (bytes.size() > 12_000_000) throw new IOException("The answer was too large.");
            }
            text = bytes.toString("UTF-8");
        }
        if (code >= 400) throw new IOException(code == 404 ? "The video is not available." : "The server answered HTTP " + code + ".");
        return text;
    }

    private void watch() {
        long lastBucket = -1, lastClip = -COOLDOWN_MS;
        try {
            while (running) {
                Thread.sleep(1000);
                long now = System.currentTimeMillis();
                if (startedAt == 0 && recording() != null) startedAt = now;
                if (startedAt > 0 && now - startedAt > limitMs) { stop("Reached the 2-hour monitoring limit.", true); return; }
                long done = now / 1000 / BUCKET_SECONDS - 1;
                if (done != lastBucket) {
                    lastBucket = done;
                    int[] history = new int[HISTORY];
                    for (int i = 0; i < HISTORY; i++) history[i] = counts.getOrDefault(done - HISTORY + i, 0);
                    int count = counts.getOrDefault(done, 0);
                    long oldest = done - HISTORY;
                    counts.keySet().removeIf(bucket -> bucket < oldest);
                    double baseline = mean(history);
                    if (startedAt > 0) {
                        long spikeAt = (done * BUCKET_SECONDS + BUCKET_SECONDS / 2) * 1000L - startedAt;
                        if (spikeAt > 0 && spikeAt - lastClip > COOLDOWN_MS && isSpike(history, count)) {
                            lastClip = spikeAt;
                            pending.add(new Spike(now + afterMs + 5000, Math.max(0, spikeAt - beforeMs), count, baseline));
                        }
                    }
                    listener.onStatus(status(now, count, baseline));
                }
                for (Spike spike : pending) if (spike.dueAt() <= now && pending.remove(spike)) listener.onSpike(spike);
            }
        } catch (InterruptedException ignored) {
            // Stopped.
        }
    }

    private String status(long now, int count, double baseline) {
        String video;
        if (startedAt == 0) video = "Waiting for the stream to start recording…";
        else {
            long seconds = (now - startedAt) / 1000;
            video = String.format(Locale.US, "Recording %d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        }
        String chat = chatConnected
            ? String.format(Locale.US, "%d chat messages in the last 10 s (baseline %.1f)", count, baseline)
            : "Connecting to " + (YOUTUBE.equals(site) ? "YouTube" : "Twitch") + " chat…";
        return video + "\n" + chat;
    }

    /** Ends any recorder process still writing into this monitor's folder, such as FFmpeg; spares the app's own clip cutters. */
    private void killRemaining() {
        String marker = folder.getAbsolutePath();
        int self = android.os.Process.myPid();
        File[] processes = new File("/proc").listFiles();
        if (processes == null) return;
        for (File entry : processes) {
            if (!entry.getName().matches("\\d+")) continue;
            int pid = Integer.parseInt(entry.getName());
            if (pid == self) continue;
            try (FileInputStream in = new FileInputStream(new File(entry, "cmdline"))) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
                String command = bytes.toString("UTF-8").replace('\0', ' ');
                if (command.contains(marker) && !command.contains("/" + SEGMENTS + "/")) android.os.Process.killProcess(pid);
            } catch (Exception ignored) {
                // Not ours, or already gone.
            }
        }
    }

    private static String brief(Exception error) {
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage().trim();
        String[] lines = message.split("\n");
        String last = lines[lines.length - 1].trim();
        return last.length() > 300 ? last.substring(0, 300) : last;
    }
}
