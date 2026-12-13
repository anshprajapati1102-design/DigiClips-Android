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

/** Measures loudness and transients in one-second windows; they indicate activity, not guaranteed viral content. */
final class AudioHighlights {
    static Highlight.Signal analyze(Context context, Uri uri) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        List<Double> loudness = new ArrayList<>(), jumps = new ArrayList<>();
        try {
            if ("file".equals(uri.getScheme()) && uri.getPath() != null) extractor.setDataSource(uri.getPath());
            else extractor.setDataSource(context, uri, null);
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { format = candidate; extractor.selectTrack(i); break; }
            }
            if (format == null) throw new IOException("No audio track to analyze.");
            decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            decoder.configure(format, null, null, 0); decoder.start();
            int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE), channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            int encoding = android.media.AudioFormat.ENCODING_PCM_16BIT;
            boolean inputDone = false, outputDone = false;
            long bucket = 0, samples = 0;
            double square = 0, jump = 0, previous = 0;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (!outputDone) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                if (!inputDone) {
                    int index = decoder.dequeueInputBuffer(10000);
                    if (index >= 0) {
                        int n = extractor.readSampleData(decoder.getInputBuffer(index), 0);
                        if (n < 0) { decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true; }
                        else { decoder.queueInputBuffer(index, 0, n, Math.max(0, extractor.getSampleTime()), 0); extractor.advance(); }
                    }
                }
                int out = decoder.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat f = decoder.getOutputFormat(); rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    if (encoding != android.media.AudioFormat.ENCODING_PCM_16BIT && encoding != android.media.AudioFormat.ENCODING_PCM_FLOAT) throw new IOException("Unsupported audio format.");
                } else if (out >= 0) {
                    ByteBuffer data = decoder.getOutputBuffer(out).duplicate().order(ByteOrder.nativeOrder()); data.position(info.offset); data.limit(info.offset + info.size);
                    int bytes = encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT ? 4 : 2;
                    int frames = info.size / (bytes * channels);
                    for (int frame = 0; frame < frames; frame++) {
                        long second = Math.max(0, (info.presentationTimeUs + frame * 1_000_000L / rate) / 1_000_000);
                        while (bucket < second) { loudness.add(samples == 0 ? 0 : Math.sqrt(square / samples)); jumps.add(samples == 0 ? 0 : jump / samples); bucket++; square = 0; jump = 0; samples = 0; previous = 0; }
                        double value = 0; for (int c = 0; c < channels; c++) value += bytes == 4 ? data.getFloat() : data.getShort() / 32768.0;
                        value /= channels; square += value * value; jump += Math.abs(value - previous); previous = value; samples++;
                    }
                    outputDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0; decoder.releaseOutputBuffer(out, false);
                }
            }
            if (samples > 0) { loudness.add(Math.sqrt(square / samples)); jumps.add(jump / samples); }
            double[] levels = new double[loudness.size()], rates = new double[jumps.size()];
            for (int i = 0; i < levels.length; i++) levels[i] = loudness.get(i);
            for (int i = 0; i < rates.length; i++) rates[i] = jumps.get(i);
            return new Highlight.Signal(levels, rates);
        } finally { if (decoder != null) { try { decoder.stop(); } catch (Exception ignored) {} decoder.release(); } extractor.release(); }
    }
}
