package com.ciabosoftwaresolutions.dictation;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import com.getcapacitor.JSObject;
import com.getcapacitor.Logger;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * Speech-to-text that never leaves the device, using Android 12+'s
 * on-device recogniser. Unlike the default {@link SpeechRecognizer}, which
 * may hand audio to a cloud service, {@code createOnDeviceSpeechRecognizer}
 * is guaranteed to run locally — so on older Android versions, or where the
 * on-device service is missing, the plugin reports dictation as unavailable.
 *
 * <p>On Android 13+ the plugin records the microphone itself and streams the
 * audio to the recogniser ({@link RecognizerIntent#EXTRA_AUDIO_SOURCE}). The
 * recogniser then never opens the microphone, so the system's own listening
 * sounds (which Google's service plays late, when the mic closes) don't play,
 * and the app is free to give its own feedback. If the recogniser rejects
 * streamed audio, the plugin falls back to letting it use the microphone.
 */
@CapacitorPlugin(
    name = "OnDeviceDictation",
    permissions = { @Permission(strings = { Manifest.permission.RECORD_AUDIO }, alias = OnDeviceDictationPlugin.MICROPHONE) }
)
public class OnDeviceDictationPlugin extends Plugin {

    static final String MICROPHONE = "microphone";
    private static final String TAG = "OnDeviceDictation";
    private static final int SAMPLE_RATE = 16000;

    /**
     * One recogniser for the plugin's lifetime: destroying one while creating
     * the next disconnects the shared recognition service mid-start
     * (ERROR_SERVER_DISCONNECTED), ending the new session as it begins.
     */
    private SpeechRecognizer recognizer;
    /** A session is running: callbacks outside one are stale and ignored. */
    private boolean active = false;
    private String lastText = "";

    /** Streamed audio (Android 13+). */
    private boolean streamAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    private AudioRecord record;
    private Thread pump;
    private volatile boolean pumping = false;
    private String language = "en-US";
    private boolean partial = true;
    private boolean anyResult = false;

    private boolean onDeviceSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(getContext());
    }

    @PluginMethod
    public void isAvailable(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("available", onDeviceSupported());
        call.resolve(ret);
    }

    @Override
    @PluginMethod
    public void checkPermissions(PluginCall call) {
        call.resolve(permissionStatus());
    }

    @Override
    @PluginMethod
    public void requestPermissions(PluginCall call) {
        if (getPermissionState(MICROPHONE) == PermissionState.GRANTED) {
            call.resolve(permissionStatus());
        } else {
            requestPermissionForAlias(MICROPHONE, call, "permissionsCallback");
        }
    }

    @PermissionCallback
    private void permissionsCallback(PluginCall call) {
        call.resolve(permissionStatus());
    }

    private JSObject permissionStatus() {
        JSObject ret = new JSObject();
        ret.put("microphone", getPermissionState(MICROPHONE).toString());
        ret.put("speechRecognition", "granted");
        return ret;
    }

    @PluginMethod
    public void start(PluginCall call) {
        if (!onDeviceSupported()) {
            call.reject("On-device recognition is not available on this device.", "UNAVAILABLE");
            return;
        }
        if (getPermissionState(MICROPHONE) != PermissionState.GRANTED) {
            call.reject("Microphone permission is required.", "PERMISSION_DENIED");
            return;
        }
        language = call.getString("language", "en-US");
        partial = Boolean.TRUE.equals(call.getBoolean("partialResults", true));

        getActivity().runOnUiThread(() -> {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(getContext());
                recognizer.setRecognitionListener(new Listener());
            }
            if (active) {
                active = false;
                stopAudio();
                recognizer.cancel();
            }
            try {
                begin();
                call.resolve();
            } catch (Exception e) {
                active = false;
                stopAudio();
                call.reject(e.getMessage(), "START_FAILED");
            }
        });
    }

    /** Starts a session — with streamed audio when possible. */
    private void begin() throws IOException {
        lastText = "";
        anyResult = false;
        active = true;

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, partial);
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        ParcelFileDescriptor source = null;
        if (streamAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                source = startAudio();
            } catch (IOException | RuntimeException e) {
                // This device can't record 16 kHz mono itself: let the
                // recogniser open the microphone instead, from now on.
                Logger.warn(TAG, "Couldn't stream audio (" + e.getMessage() + "); using the recogniser's microphone");
                streamAudio = false;
                stopAudio();
            }
        }
        if (source != null) {
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, source);
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE);
        }
        recognizer.startListening(intent);
    }

    @PluginMethod
    public void stop(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            // Closing the audio stream tells the recogniser the speech is over.
            stopAudio();
            if (recognizer != null && active) recognizer.stopListening();
            call.resolve();
        });
    }

    @Override
    protected void handleOnDestroy() {
        active = false;
        stopAudio();
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
    }

    // ── Streamed audio ────────────────────────────────────────────

    @SuppressLint("MissingPermission") // checked in start()
    private ParcelFileDescriptor startAudio() throws IOException {
        int min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        record = new AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            Math.max(min, SAMPLE_RATE)
        );
        if (min <= 0 || record.getState() != AudioRecord.STATE_INITIALIZED) {
            throw new IOException("AudioRecord could not be initialised");
        }
        ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
        OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
        record.startRecording();
        pumping = true;
        AudioRecord rec = record;
        pump = new Thread(() -> {
            byte[] buf = new byte[Math.max(min, 3200)];
            try {
                while (pumping) {
                    int n = rec.read(buf, 0, buf.length);
                    if (n > 0) out.write(buf, 0, n);
                }
            } catch (IOException ignored) {
                // The recogniser closed its end — the session is over.
            } finally {
                try {
                    out.close();
                } catch (IOException ignored) {}
            }
        }, "dictation-audio");
        pump.start();
        return pipe[0];
    }

    private void stopAudio() {
        pumping = false;
        if (record != null) {
            // Stopping unblocks the pump's read(); wait for the pump to exit
            // before releasing, so it never reads from a released recorder.
            try {
                record.stop();
            } catch (IllegalStateException ignored) {}
            if (pump != null && pump != Thread.currentThread()) {
                try {
                    pump.join(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            record.release();
            record = null;
        }
        pump = null;
    }

    // ── Events ────────────────────────────────────────────────────

    private void emitResult(Bundle bundle, boolean isFinal) {
        ArrayList<String> matches = bundle == null ? null : bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String text = matches != null && !matches.isEmpty() ? matches.get(0) : lastText;
        lastText = text;
        JSObject ret = new JSObject();
        ret.put("text", text);
        ret.put("isFinal", isFinal);
        notifyListeners("result", ret);
    }

    private void finish(String error) {
        active = false;
        stopAudio();
        JSObject ret = new JSObject();
        if (error != null) ret.put("error", error);
        notifyListeners("end", ret);
    }

    private class Listener implements RecognitionListener {

        @Override
        public void onPartialResults(Bundle partialResults) {
            if (!active) return;
            anyResult = true;
            emitResult(partialResults, false);
        }

        @Override
        public void onResults(Bundle results) {
            if (!active) return;
            emitResult(results, true);
            finish(null);
        }

        @Override
        public void onError(int error) {
            if (!active) return;
            // The recogniser refused streamed audio before hearing anything:
            // let it use the microphone itself from now on, and retry.
            if (streamAudio && !anyResult && isAudioSourceError(error)) {
                Logger.warn(TAG, "Streamed audio not accepted (error " + error + "); using the recogniser's microphone");
                streamAudio = false;
                stopAudio();
                try {
                    begin();
                    return;
                } catch (IOException e) {
                    finish("audio");
                    return;
                }
            }
            // No speech heard is a normal way for a session to end.
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                emitResult(null, true);
                finish(null);
            } else {
                finish(errorName(error));
            }
        }

        @Override
        public void onEndOfSpeech() {
            if (!active) return;
            stopAudio();
            notifyListeners("speechEnd", new JSObject());
        }

        @Override
        public void onReadyForSpeech(Bundle params) {}

        @Override
        public void onBeginningOfSpeech() {}

        @Override
        public void onRmsChanged(float rmsdB) {}

        @Override
        public void onBufferReceived(byte[] buffer) {}

        @Override
        public void onEvent(int eventType, Bundle params) {}
    }

    private static boolean isAudioSourceError(int error) {
        return (
            error == SpeechRecognizer.ERROR_AUDIO ||
            error == SpeechRecognizer.ERROR_CLIENT ||
            error == SpeechRecognizer.ERROR_SERVER ||
            error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT
        );
    }

    private static String errorName(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "audio";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "permission";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "language-unavailable";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "busy";
            default:
                return "error-" + error;
        }
    }
}
