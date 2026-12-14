package com.zebra.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.SpeakerModel;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class EngineTestActivity extends Activity {

    private static final String SPEECH_URL =
            "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";
    private static final String SPEECH_DIR = "vosk-model-small-en-us-0.15";
    private static final String SPK_URL =
            "https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip";
    private static final String SPK_DIR = "vosk-model-spk-0.4";

    private static final String KEY_ALIAS = "zebra_voice_key";
    private static final float THRESHOLD = 0.40f;

    private static final String[] PROMPTS = {
            "Hey ZEBRA, what time is it?",
            "Hey ZEBRA, open YouTube.",
            "Hey ZEBRA, what happened today?",
            "Hey ZEBRA, remind me to call my friend tomorrow.",
            "Hey ZEBRA, I am your Boss and this is my voice."
    };

    interface Job { void run() throws Exception; }

    private TextView log;
    private ScrollView scroll;
    private Button btnCheck, btnEnroll, btnTest, btnDelete;
    private boolean running = false;
    private Model speech;
    private SpeakerModel spk;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#050B1A"));
        root.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("ZEBRA Setup - Owner Voice");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        root.addView(title);

        scroll = new ScrollView(this);
        log = new TextView(this);
        log.setTextColor(Color.parseColor("#BFEFFF"));
        log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        log.setPadding(0, 24, 0, 24);
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        btnCheck = makeButton("CHECK VOICE ENGINE", "#0D2B4D", "#7FD8FF");
        btnEnroll = makeButton("ENROLL MY VOICE", "#00E5FF", "#050B1A");
        btnTest = makeButton("TEST MY VOICE", "#0D2B4D", "#7FD8FF");
        btnDelete = makeButton("DELETE VOICEPRINT", "#0D2B4D", "#FF8A80");
        root.addView(btnCheck, btnParams());
        root.addView(btnEnroll, btnParams());
        root.addView(btnTest, btnParams());
        root.addView(btnDelete, btnParams());
        setContentView(root);

        say("Voice profile: " + (profileFile().exists() ? "SAVED on this phone"
                : "not saved yet"));
        say("Use a quiet room. Hold the phone about 20 cm from your mouth.");

        btnCheck.setOnClickListener(v -> runJob(() -> {
            say("Phone CPU types: " + Arrays.toString(Build.SUPPORTED_ABIS));
            loadModels();
            say("SUCCESS. Voice engine is ready.");
        }));
        btnEnroll.setOnClickListener(v -> {
            if (!hasMic()) return;
            runJob(this::enroll);
        });
        btnTest.setOnClickListener(v -> {
            if (!hasMic()) return;
            runJob(this::testVoice);
        });
        btnDelete.setOnClickListener(v -> {
            File f = profileFile();
            if (f.exists() && f.delete()) say("Voiceprint deleted.");
            else say("No voiceprint to delete.");
        });
    }

    private Button makeButton(String text, String bg, String fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.parseColor(fg));
        b.setBackgroundColor(Color.parseColor(bg));
        return b;
    }

    private LinearLayout.LayoutParams btnParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 130);
        lp.setMargins(0, 10, 0, 0);
        return lp;
    }

    private void say(String s) {
        runOnUiThread(() -> {
            log.append(s + "\n");
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void setButtons(boolean on) {
        btnCheck.setEnabled(on);
        btnEnroll.setEnabled(on);
        btnTest.setEnabled(on);
        btnDelete.setEnabled(on);
    }

    private void runJob(Job job) {
        if (running) return;
        running = true;
        setButtons(false);
        new Thread(() -> {
            try {
                job.run();
            } catch (Throwable t) {
                say("FAILED: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
            running = false;
            runOnUiThread(() -> setButtons(true));
        }).start();
    }

    private boolean hasMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            say("ZEBRA needs the microphone only while you press a button here. "
                    + "Tap Allow, then press the button again.");
            return false;
        }
        return true;
    }

    // ---------- Enrollment and testing ----------

    private void enroll() throws Exception {
        loadModels();
        ArrayList<float[]> samples = new ArrayList<>();
        for (int i = 0; i < PROMPTS.length; i++) {
            int tries = 0;
            while (true) {
                say("");
                say("Sentence " + (i + 1) + " of " + PROMPTS.length + ". Please say:");
                say("   \"" + PROMPTS[i] + "\"");
                Thread.sleep(3000);
                say(">>> SPEAK NOW (5 seconds)");
                float[] v = recordVector(5);
                if (v != null) {
                    samples.add(normalize(v));
                    say("Sample " + (i + 1) + " saved.");
                    break;
                }
                tries++;
                say("Not enough speech heard. Please try again, a little louder.");
                if (tries >= 3) throw new Exception("Could not capture your voice. "
                        + "Try a quieter place.");
            }
        }
        float[] avg = new float[samples.get(0).length];
        for (float[] s : samples) {
            for (int k = 0; k < avg.length; k++) avg[k] += s[k] / samples.size();
        }
        avg = normalize(avg);
        say("");
        say("Consistency check (smaller = more similar):");
        for (int i = 0; i < samples.size(); i++) {
            say("  sample " + (i + 1) + ": " + fmt(cosDist(samples.get(i), avg)));
        }
        saveProfile(avg);
        say("DONE. Your encrypted voiceprint is saved on this phone.");
    }

    private void testVoice() throws Exception {
        float[] stored = loadProfile();
        if (stored == null) {
            say("No voiceprint yet. Tap ENROLL MY VOICE first.");
            return;
        }
        loadModels();
        say("");
        say("Please say: \"Hey ZEBRA, what time is it?\"");
        Thread.sleep(2500);
        say(">>> SPEAK NOW (4 seconds)");
        float[] v = recordVector(4);
        if (v == null) {
            say("Not enough speech heard. Try again.");
            return;
        }
        float d = cosDist(normalize(v), stored);
        say("Distance: " + fmt(d) + "   (limit " + fmt(THRESHOLD) + ")");
        say(d < THRESHOLD ? "RESULT: MATCH - sounds like the owner."
                : "RESULT: NO MATCH - does not sound like the owner.");
    }

    private float[] recordVector(int seconds) throws Exception {
        int rate = 16000;
        int minBuf = AudioRecord.getMinBufferSize(rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(minBuf, rate);
        AudioRecord ar = new AudioRecord(MediaRecorder.AudioSource.MIC, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
        if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
            ar.release();
            throw new Exception("Microphone could not start. "
                    + "Another app may be using it.");
        }
        Recognizer rec = new Recognizer(speech, 16000.0f, spk);
        try {
            short[] buf = new short[2000];
            long end = System.currentTimeMillis() + seconds * 1000L;
            ar.startRecording();
            while (System.currentTimeMillis() < end) {
                int n = ar.read(buf, 0, buf.length);
                if (n > 0) rec.acceptWaveForm(buf, n);
            }
            ar.stop();
            JSONObject o = new JSONObject(rec.getFinalResult());
            String heard = o.optString("text", "");
            say("   (heard as: " + heard + ")");
            JSONArray a = o.optJSONArray("spk");
            if (a == null) return null;
            say("   speech frames used: " + o.optInt("spk_frames", 0));
            float[] v = new float[a.length()];
            for (int i = 0; i < v.length; i++) v[i] = (float) a.getDouble(i);
            return v;
        } finally {
            ar.release();
            rec.close();
        }
    }

    private static float[] normalize(float[] v) {
        double s = 0;
        for (float x : v) s += x * x;
        double n = Math.sqrt(s);
        float[] r = new float[v.length];
        if (n == 0) return r;
        for (int i = 0; i < v.length; i++) r[i] = (float) (v[i] / n);
        return r;
    }

    private static float cosDist(float[] a, float[] b) {
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return (float) (1.0 - dot / (Math.sqrt(na) * Math.sqrt(nb)));
    }

    private static String fmt(float x) {
        return String.format(java.util.Locale.US, "%.3f", x);
    }

    // ---------- Encrypted voiceprint storage ----------

    private File profileFile() {
        return new File(getFilesDir(), "voiceprint.bin");
    }

    private SecretKey getKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            return kg.generateKey();
        }
        return (SecretKey) ks.getKey(KEY_ALIAS, null);
    }

    private void saveProfile(float[] v) throws Exception {
        ByteBuffer bb = ByteBuffer.allocate(4 + 4 * v.length);
        bb.putInt(v.length);
        for (float x : v) bb.putFloat(x);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, getKey());
        byte[] iv = c.getIV();
        byte[] ct = c.doFinal(bb.array());
        try (FileOutputStream os = new FileOutputStream(profileFile())) {
            os.write(iv.length);
            os.write(iv);
            os.write(ct);
        }
    }

    private float[] loadProfile() throws Exception {
        File f = profileFile();
        if (!f.exists()) return null;
        byte[] all = new byte[(int) f.length()];
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            in.readFully(all);
        }
        int ivLen = all[0] & 0xFF;
        byte[] iv = Arrays.copyOfRange(all, 1, 1 + ivLen);
        byte[] ct = Arrays.copyOfRange(all, 1 + ivLen, all.length);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
        ByteBuffer bb = ByteBuffer.wrap(c.doFinal(ct));
        int n = bb.getInt();
        float[] v = new float[n];
        for (int i = 0; i < n; i++) v[i] = bb.getFloat();
        return v;
    }

    // ---------- Models: download and load ----------

    private void loadModels() throws Exception {
        if (speech != null && spk != null) return;
        File models = new File(getFilesDir(), "models");
        models.mkdirs();
        ensure(SPEECH_URL, SPEECH_DIR, models);
        ensure(SPK_URL, SPK_DIR, models);
        say("Loading voice engine (about 5 seconds)...");
        speech = new Model(new File(models, SPEECH_DIR).getAbsolutePath());
        spk = new SpeakerModel(new File(models, SPK_DIR).getAbsolutePath());
        say("Voice engine loaded.");
    }

    private void ensure(String url, String dirName, File models) throws Exception {
        File dir = new File(models, dirName);
        File done = new File(dir, ".done");
        if (done.exists()) return;
        say(dirName + ": downloading (use Wi-Fi)...");
        File zip = new File(getCacheDir(), dirName + ".zip");
        download(url, zip);
        say(dirName + ": unpacking...");
        unzip(zip, models);
        zip.delete();
        if (!dir.exists()) throw new Exception("Folder " + dirName + " not found");
        done.createNewFile();
        say(dirName + ": ready.");
    }

    private void download(String urlStr, File out) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        if (code != 200) throw new Exception("Download failed, server code " + code);
        try (InputStream in = new BufferedInputStream(c.getInputStream());
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
    }

    private void unzip(File zip, File destDir) throws Exception {
        String destPath = destDir.getCanonicalPath() + File.separator;
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(
                new FileInputStream(zip)))) {
            ZipEntry e;
            byte[] buf = new byte[32768];
            while ((e = zis.getNextEntry()) != null) {
                File f = new File(destDir, e.getName());
                if (!f.getCanonicalPath().startsWith(destPath)) {
                    throw new Exception("Unsafe file path in zip");
                }
                if (e.isDirectory()) {
                    f.mkdirs();
                } else {
                    f.getParentFile().mkdirs();
                    try (OutputStream os = new FileOutputStream(f)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) os.write(buf, 0, n);
                    }
                }
            }
        }
    }

        @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (spk != null) spk.close();
            if (speech != null) speech.close();
        } catch (Exception e) {
            // ignore
        }
    }
}
