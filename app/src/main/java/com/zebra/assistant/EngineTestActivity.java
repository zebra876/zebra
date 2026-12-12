package com.zebra.assistant;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.SpeakerModel;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class EngineTestActivity extends Activity {

    private static final String SPEECH_URL =
            "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";
    private static final String SPEECH_DIR = "vosk-model-small-en-us-0.15";
    private static final String SPK_URL =
            "https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip";
    private static final String SPK_DIR = "vosk-model-spk-0.4";

    private TextView log;
    private ScrollView scroll;
    private Button btn;
    private boolean running = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#050B1A"));
        root.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("ZEBRA Setup - Voice Engine Test");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        root.addView(title);

        scroll = new ScrollView(this);
        log = new TextView(this);
        log.setTextColor(Color.parseColor("#BFEFFF"));
        log.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        log.setPadding(0, 24, 0, 24);
        log.setText("Use Wi-Fi. This downloads about 54 MB of voice models from "
                + "alphacephei.com (the official Vosk site). No personal data is sent.\n");
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        btn = new Button(this);
        btn.setText("DOWNLOAD AND TEST");
        btn.setTextColor(Color.parseColor("#050B1A"));
        btn.setBackgroundColor(Color.parseColor("#00E5FF"));
        root.addView(btn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 150));

        setContentView(root);
        btn.setOnClickListener(v -> start());
    }

    private void say(String s) {
        runOnUiThread(() -> {
            log.append(s + "\n");
            scroll.post(() -> scroll.fullScroll(View_FOCUS_DOWN));
        });
    }

    private static final int View_FOCUS_DOWN = 130;

    private void start() {
        if (running) return;
        running = true;
        btn.setEnabled(false);
        new Thread(() -> {
            try {
                work();
            } catch (Throwable t) {
                say("FAILED: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
            running = false;
            runOnUiThread(() -> btn.setEnabled(true));
        }).start();
    }

    private void work() throws Exception {
        say("Phone CPU types: " + Arrays.toString(Build.SUPPORTED_ABIS));
        say("App memory limit: "
                + (Runtime.getRuntime().maxMemory() / (1024 * 1024)) + " MB");

        File models = new File(getFilesDir(), "models");
        models.mkdirs();

        ensure(SPEECH_URL, SPEECH_DIR, models);
        ensure(SPK_URL, SPK_DIR, models);

        say("Loading models...");
        long t0 = System.currentTimeMillis();
        Model speech = new Model(new File(models, SPEECH_DIR).getAbsolutePath());
        say("Speech model loaded.");
        SpeakerModel spk = new SpeakerModel(new File(models, SPK_DIR).getAbsolutePath());
        say("Speaker model loaded.");
        Recognizer rec = new Recognizer(speech, 16000.0f, spk);
        say("Recognizer created with speaker identification.");
        rec.close();
        spk.close();
        speech.close();
        long ms = System.currentTimeMillis() - t0;
        say("SUCCESS. Voice engine works on this phone. Load time: " + ms + " ms.");
    }

    private void ensure(String url, String dirName, File models) throws Exception {
        File dir = new File(models, dirName);
        File done = new File(dir, ".done");
        if (done.exists()) {
            say(dirName + ": already downloaded.");
            return;
        }
        say(dirName + ": downloading...");
        File zip = new File(getCacheDir(), dirName + ".zip");
        download(url, zip);
        say(dirName + ": unpacking...");
        unzip(zip, models);
        zip.delete();
        if (!dir.exists()) throw new Exception("Folder " + dirName + " not found after unpacking");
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
        long total = c.getContentLengthLong();
        long got = 0;
        int lastPct = -10;
        try (InputStream in = new BufferedInputStream(c.getInputStream());
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                got += n;
                if (total > 0) {
                    int pct = (int) (got * 100 / total);
                    if (pct >= lastPct + 10) {
                        lastPct = pct;
                        say("  " + pct + "%");
                    }
                }
            }
        }
    }

    private void unzip(File zip, File destDir) throws Exception {
        String destPath = destDir.getCanonicalPath() + File.separator;
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(
                new java.io.FileInputStream(zip)))) {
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
                                               }
