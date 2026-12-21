package id.jejak.lari;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

/** Suara Indonesia lewat mesin TTS di HP. Kalau tidak ada, tinggal getar. */
final class Voice {
    static final int LOADING = 0, READY = 1, NONE = 2;
    int status = LOADING;
    private final java.util.concurrent.atomic.AtomicInteger queued = new java.util.concurrent.atomic.AtomicInteger();
    Runnable onStatus;
    private final TextToSpeech tts;
    private final AudioManager am;
    private final Vibrator vib;
    private final AudioFocusRequest focus;

    Voice(Context c) {
        am = c.getSystemService(AudioManager.class);
        vib = c.getSystemService(Vibrator.class);
        AudioAttributes at = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(at).build();
        tts = new TextToSpeech(c.getApplicationContext(), s -> ready(s, at));
    }

    private void ready(int s, AudioAttributes at) {
        boolean ok = false;
        if (s == TextToSpeech.SUCCESS) {
            ok = tts.setLanguage(Fmt.ID) >= TextToSpeech.LANG_AVAILABLE;
            // Bahasa bisa terdaftar padahal datanya belum diunduh. Saat lari tidak ada internet, jadi harus benar-benar terpasang.
            android.speech.tts.Voice v = ok ? tts.getVoice() : null;
            if (v != null && v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) ok = false;
            tts.setAudioAttributes(at);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { done(); }
                @Override public void onError(String id) { done(); }
            });
        }
        status = ok ? READY : NONE;
        if (onStatus != null) onStatus.run();
    }

    void say(String text) {
        if (status != READY) return;
        am.requestAudioFocus(focus);
        queued.incrementAndGet();
        android.util.Log.d("jejak", "ucap: " + text);
        if (tts.speak(text, TextToSpeech.QUEUE_ADD, null, "j" + System.nanoTime()) != TextToSpeech.SUCCESS) done();
    }

    /** Musik baru dikembalikan keras setelah semua kalimat dalam antrean selesai. */
    private void done() { if (queued.decrementAndGet() <= 0) { queued.set(0); am.abandonAudioFocusRequest(focus); android.util.Log.d("jejak", "ucap selesai"); } }

    void buzz(long... pattern) { if (vib != null) vib.vibrate(VibrationEffect.createWaveform(pattern, -1)); }

    void close() { am.abandonAudioFocusRequest(focus); tts.shutdown(); }
}
