package app.clipstudio.mobile;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

/** Decodes only the requested interval, then recognizes 16 kHz mono PCM locally. */
final class Transcription {
    static List<Highlight.Word> recognize(Context context, Uri source, SpeechModels.Spec spec, long startMs, long endMs) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        List<Highlight.Word> words = new ArrayList<>();
        try (Model model = new Model(SpeechModels.path(context, spec).getAbsolutePath());
             Recognizer recognizer = new Recognizer(model, 16000)) {
            recognizer.setWords(true);
            if ("file".equals(source.getScheme()) && source.getPath() != null) extractor.setDataSource(source.getPath());
            else extractor.setDataSource(context, source, null);
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { track = i; format = candidate; break; }
            }
            if (track < 0) throw new IOException("This video has no audio track.");
            extractor.selectTrack(track);
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            decoder.configure(format, null, null, 0);
            decoder.start();
            int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            int encoding = android.media.AudioFormat.ENCODING_PCM_16BIT;
            boolean inputDone = false, outputDone = false;
            long sampleIndex = 0;
            byte[] pcm = new byte[8192];
            int used = 0;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (!outputDone) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Caption generation cancelled.");
                if (!inputDone) {
                    int index = decoder.dequeueInputBuffer(10000);
                    if (index >= 0) {
                        ByteBuffer buffer = decoder.getInputBuffer(index);
                        int n = extractor.readSampleData(buffer, 0);
                        long time = extractor.getSampleTime();
                        if (n < 0 || time >= endMs * 1000) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            decoder.queueInputBuffer(index, 0, n, Math.max(0, time), 0);
                            extractor.advance();
                        }
                    }
                }
                int out = decoder.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat decoded = decoder.getOutputFormat();
                    rate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if (decoded.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = decoded.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    if (encoding != android.media.AudioFormat.ENCODING_PCM_16BIT && encoding != android.media.AudioFormat.ENCODING_PCM_FLOAT) throw new IOException("Unsupported decoded audio format.");
                } else if (out >= 0) {
                    ByteBuffer buffer = decoder.getOutputBuffer(out).duplicate().order(ByteOrder.nativeOrder());
                    buffer.position(info.offset); buffer.limit(info.offset + info.size);
                    int bytes = encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT ? 4 : 2;
                    int frames = info.size / (bytes * channels);
                    for (int frame = 0; frame < frames; frame++) {
                        long time = info.presentationTimeUs + frame * 1_000_000L / rate;
                        double sum = 0;
                        for (int c = 0; c < channels; c++) sum += bytes == 4 ? buffer.getFloat() : buffer.getShort() / 32768.0;
                        if (time < startMs * 1000 || time >= endMs * 1000) continue;
                        while (startMs * 1000 + sampleIndex * 1_000_000L / 16000 <= time) {
                            short sample = (short)Math.max(-32768, Math.min(32767, Math.round(sum / channels * 32767)));
                            pcm[used++] = (byte)sample; pcm[used++] = (byte)(sample >> 8);
                            sampleIndex++;
                            if (used == pcm.length) { if (recognizer.acceptWaveForm(pcm, used)) append(words, recognizer.getResult()); used = 0; }
                        }
                    }
                    outputDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    decoder.releaseOutputBuffer(out, false);
                }
            }
            if (used > 0 && recognizer.acceptWaveForm(pcm, used)) append(words, recognizer.getResult());
            append(words, recognizer.getFinalResult());
            return words;
        } finally {
            if (decoder != null) { try { decoder.stop(); } catch (Exception ignored) {} decoder.release(); }
            extractor.release();
        }
    }

    private static void append(List<Highlight.Word> words, String json) throws Exception {
        JSONArray result = new JSONObject(json).optJSONArray("result");
        if (result == null) return;
        for (int i = 0; i < result.length(); i++) {
            JSONObject word = result.getJSONObject(i);
            long start = Math.round(word.getDouble("start") * 1000);
            long end = Math.round(word.getDouble("end") * 1000);
            if (end > start) words.add(new Highlight.Word(word.getString("word"), start, end));
        }
    }
}
