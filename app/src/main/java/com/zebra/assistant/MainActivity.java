package com.zebra.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_AUTH = 2;
    private static final long SESSION_MS = 10 * 60 * 1000L;

    private CoreView core;
    private TextView status, heard, reply;
    private Button micBtn, langBtn, lockBtn;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private int langIndex = 0;

    private boolean authenticated = false;
    private boolean authInProgress = false;
    private long lastAuth = 0;
    private int replyCount = 0;

    private final String[] tags = {"bn-BD", "en-US", "hi-IN", "ur-PK"};
    private final String[] names = {"Bangla", "English", "Hindi", "Urdu"};

    private final String[] echo = {
            "আপনি বলেছেন: ", "You said: ", "आपने कहा: ", "آپ نے کہا: "};
    private final String[] echoBoss = {
            "অবশ্যই, বস। আপনি বলেছেন: ",
            "Certainly, Boss. You said: ",
            "ज़रूर, बॉस। आपने कहा: ",
            "جی بالکل، باس۔ آپ نے کہا: "};

    private final String[][] greetings = {
            {"শুভ সকাল, বস। ZEBRA অনলাইনে আছে এবং আপনাকে সাহায্য করতে প্রস্তুত।",
             "শুভ অপরাহ্ন, বস। ZEBRA অনলাইনে আছে এবং আপনাকে সাহায্য করতে প্রস্তুত।",
             "শুভ সন্ধ্যা, বস। ZEBRA অনলাইনে আছে এবং আপনাকে সাহায্য করতে প্রস্তুত।"},
            {"Good morning, Boss. ZEBRA is online and ready to assist you.",
             "Good afternoon, Boss. ZEBRA is online and ready to assist you.",
             "Good evening, Boss. ZEBRA is online and ready to assist you."},
            {"सुप्रभात, बॉस। ZEBRA ऑनलाइन है और आपकी मदद के लिए तैयार है।",
             "शुभ दोपहर, बॉस। ZEBRA ऑनलाइन है और आपकी मदद के लिए तैयार है।",
             "शुभ संध्या, बॉस। ZEBRA ऑनलाइन है और आपकी मदद के लिए तैयार है।"},
            {"صبح بخیر، باس۔ ZEBRA آن لائن ہے اور آپ کی مدد کے لیے تیار ہے۔",
             "دوپہر بخیر، باس۔ ZEBRA آن لائن ہے اور آپ کی مدد کے لیے تیار ہے۔",
             "شام بخیر، باس۔ ZEBRA آن لائن ہے اور آپ کی مدد کے لیے تیار ہے۔"}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#050B1A"));
        root.setPadding(32, 48, 32, 32);

        TextView title = makeText("ZEBRA", 28, "#00E5FF");
        title.setLetterSpacing(0.3f);
        status = makeText("Locked", 14, "#7FD8FF");

        core = new CoreView(this);

        heard = makeText("", 16, "#FFFFFF");
        reply = makeText("", 16, "#00E5FF");

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 24, 0, 0);

        langBtn = new Button(this);
        langBtn.setText("Language: " + names[langIndex]);
        langBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        langBtn.setTextColor(Color.parseColor("#7FD8FF"));
        langBtn.setBackgroundColor(Color.parseColor("#0D2B4D"));

        lockBtn = new Button(this);
        lockBtn.setText("LOCK");
        lockBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lockBtn.setTextColor(Color.parseColor("#FF8A80"));
        lockBtn.setBackgroundColor(Color.parseColor("#0D2B4D"));

        micBtn = new Button(this);
        micBtn.setText("UNLOCK ZEBRA");
        micBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        micBtn.setTextColor(Color.parseColor("#050B1A"));
        micBtn.setBackgroundColor(Color.parseColor("#00E5FF"));

        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, 150, 1f);
        lp1.setMargins(0, 0, 8, 0);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, 150, 0.7f);
        lp2.setMargins(8, 0, 8, 0);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, 150, 1.2f);
        lp3.setMargins(8, 0, 0, 0);
        row.addView(langBtn, lp1);
        row.addView(lockBtn, lp2);
        row.addView(micBtn, lp3);

        root.addView(title);
        root.addView(status);
        root.addView(core, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(heard);
        root.addView(reply);
        root.addView(row);
        setContentView(root);

        langBtn.setOnClickListener(v -> {
            langIndex = (langIndex + 1) % tags.length;
            langBtn.setText("Language: " + names[langIndex]);
        });
        lockBtn.setOnClickListener(v -> lockNow());
        micBtn.setOnClickListener(v -> onMicTapped());

        tts = new TextToSpeech(this, st -> {
            ttsReady = (st == TextToSpeech.SUCCESS);
            if (ttsReady) {
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {
                        runOnUiThread(() -> setUi(CoreView.SPEAKING));
                    }
                    @Override public void onDone(String id) {
                        runOnUiThread(() -> setUi(CoreView.STANDBY));
                    }
                    @Override public void onError(String id) {
                        runOnUiThread(() -> setUi(CoreView.STANDBY));
                    }
                });
            }
        });

        updateLockUi();
    }

    // ---------- Security: lock and unlock ----------

    private boolean isSessionValid() {
        return authenticated
                && (SystemClock.elapsedRealtime() - lastAuth) < SESSION_MS;
    }

    private void authenticate() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) {
            status.setText("Set a screen lock (PIN, pattern, password or fingerprint) "
                    + "in your phone Settings first. Without it ZEBRA cannot verify you.");
            return;
        }
        Intent i = km.createConfirmDeviceCredentialIntent(
                "ZEBRA", "Confirm it is you to unlock ZEBRA");
        if (i == null) {
            status.setText("Screen lock check is not available on this phone.");
            return;
        }
        authInProgress = true;
        startActivityForResult(i, REQ_AUTH);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_AUTH) {
            authInProgress = false;
            if (resultCode == RESULT_OK) {
                authenticated = true;
                lastAuth = SystemClock.elapsedRealtime();
                updateLockUi();
                greet();
            } else {
                authenticated = false;
                updateLockUi();
                status.setText("Authentication cancelled. ZEBRA stays locked.");
            }
        }
    }

    private void lockNow() {
        authenticated = false;
        if (tts != null) tts.stop();
        if (recognizer != null) recognizer.cancel();
        heard.setText("");
        reply.setText("");
        core.setState(CoreView.STANDBY);
        updateLockUi();
    }

    private void updateLockUi() {
        if (isSessionValid()) {
            micBtn.setText("TAP TO SPEAK");
            setUi(CoreView.STANDBY);
        } else {
            micBtn.setText("UNLOCK ZEBRA");
            core.setState(CoreView.STANDBY);
            status.setText("Locked");
        }
    }

        @Override
    protected void onStop() {
        super.onStop();
        if (tts != null) tts.stop();
        if (recognizer != null) recognizer.cancel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isSessionValid() && authenticated) lockNow();
        else updateLockUi();
    }
    private void greet() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int slot = h < 12 ? 0 : (h < 17 ? 1 : 2);
        String g = greetings[langIndex][slot];
        heard.setText("");
        reply.setText("ZEBRA: " + g);
        setUi(CoreView.THINKING);
        speak(g);
    }

    // ---------- UI helpers ----------

    private TextView makeText(String text, int sp, String color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(Color.parseColor(color));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 8, 0, 8);
        return t;
    }

    private void setUi(int state) {
        core.setState(state);
        if (state == CoreView.LISTENING) status.setText("I'm listening, Boss.");
        else if (state == CoreView.THINKING) status.setText("Thinking...");
        else if (state == CoreView.SPEAKING) status.setText("Speaking...");
        else status.setText(isSessionValid() ? "Standby" : "Locked");
    }

    // ---------- Voice ----------

    private void onMicTapped() {
        int s = core.getState();
        if (s == CoreView.SPEAKING) {
            tts.stop();
            setUi(CoreView.STANDBY);
            return;
        }
        if (s == CoreView.LISTENING) {
            if (recognizer != null) recognizer.cancel();
            setUi(CoreView.STANDBY);
            return;
        }
        if (!isSessionValid()) {
            authenticate();
            return;
        }
        startListening();
    }

    private void startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.setText("No speech recognition service found on this phone.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(listener);
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tags[langIndex]);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        heard.setText("");
        reply.setText("");
        setUi(CoreView.LISTENING);
        recognizer.startListening(i);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 1 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            if (isSessionValid()) startListening();
        } else {
            status.setText("Microphone permission denied. ZEBRA cannot hear you.");
        }
    }

    private void handleText(String text) {
        heard.setText("You: " + text);
        replyCount++;
        String prefix = (replyCount % 2 == 1) ? echoBoss[langIndex] : echo[langIndex];
        String answer = prefix + text;
        reply.setText("ZEBRA: " + answer);
        setUi(CoreView.THINKING);
        speak(answer);
    }

    private void speak(String text) {
        if (!ttsReady) {
            setUi(CoreView.STANDBY);
            status.setText("Text-to-speech is not ready on this phone.");
            return;
        }
        int r = tts.setLanguage(Locale.forLanguageTag(tags[langIndex]));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            setUi(CoreView.STANDBY);
            status.setText("This phone has no " + names[langIndex] + " voice installed.");
            return;
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zebra");
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float rms) {
            float l = (rms + 2f) / 12f;
            if (l < 0f) l = 0f;
            if (l > 1f) l = 1f;
            core.setLevel(l);
        }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { setUi(CoreView.THINKING); }
        @Override public void onError(int error) {
            setUi(CoreView.STANDBY);
            String msg;
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                    msg = "I could not understand. Please try again."; break;
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    msg = "I did not hear anything."; break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    msg = "Speech service needs internet or is unavailable."; break;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    msg = "Microphone permission is missing."; break;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                    msg = "Speech service is busy. Try again."; break;
                default:
                    msg = "Speech error code " + error;
            }
            status.setText(msg);
        }
        @Override public void onResults(Bundle results) {
            ArrayList<String> list =
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (list != null && !list.isEmpty()) {
                handleText(list.get(0));
            } else {
                setUi(CoreView.STANDBY);
                status.setText("I could not understand. Please try again.");
            }
        }
        @Override public void onPartialResults(Bundle partial) {
            ArrayList<String> list =
                    partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (list != null && !list.isEmpty()) heard.setText("You: " + list.get(0));
        }
        @Override public void onEvent(int type, Bundle params) { }
    };

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (recognizer != null) recognizer.destroy();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }

    // ---------- The animated holographic core ----------
    static class CoreView extends View {
        static final int STANDBY = 0, LISTENING = 1, THINKING = 2, SPEAKING = 3;
        private int state = STANDBY;
        private float level = 0f, target = 0f;
        private final long start = System.currentTimeMillis();
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        CoreView(Context c) {
            super(c);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeCap(Paint.Cap.ROUND);
            fill.setStyle(Paint.Style.FILL);
            bar.setStyle(Paint.Style.FILL);
        }

        void setState(int s) { state = s; }
        int getState() { return state; }
        void setLevel(float l) { target = l; }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h * 0.42f;
            float t = (System.currentTimeMillis() - start) / 1000f;
            level += (target - level) * 0.2f;
            float base = Math.min(w, h) * 0.2f;

            float pulse, spin;
            int color;
            if (state == LISTENING) {
                pulse = 1f + 0.10f * level + 0.02f * (float) Math.sin(t * 6);
                color = 0xFF00E5FF; spin = 90f;
            } else if (state == THINKING) {
                pulse = 1f + 0.04f * (float) Math.sin(t * 8);
                color = 0xFF7FD8FF; spin = 240f;
            } else if (state == SPEAKING) {
                pulse = 1f + 0.06f * (float) Math.sin(t * 10)
                        + 0.03f * (float) Math.sin(t * 17);
                color = 0xFF00B0FF; spin = 120f;
            } else {
                pulse = 1f + 0.03f * (float) Math.sin(t * 1.5f);
                color = 0xFF1E6FD9; spin = 25f;
            }
            float r = base * pulse;

            glow.setShader(new RadialGradient(cx, cy, r * 2.4f,
                    (color & 0x00FFFFFF) | 0x70000000, 0x00000000,
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r * 2.4f, glow);

            fill.setColor((color & 0x00FFFFFF) | 0xB0000000);
            canvas.drawCircle(cx, cy, r, fill);

            ring.setColor(color);
            for (int i = 0; i < 3; i++) {
                float rr = base * (1.45f + 0.4f * i) * pulse;
                ring.setStrokeWidth(6 - i * 1.5f);
                rect.set(cx - rr, cy - rr, cx + rr, cy + rr);
                float dir = (i % 2 == 0) ? 1f : -1f;
                float a = t * spin * dir * (1f + 0.4f * i);
                canvas.drawArc(rect, a, 110, false, ring);
                canvas.drawArc(rect, a + 180, 110, false, ring);
            }

            int n = 21;
            float bw = w / (n * 2.2f);
            float baseY = h * 0.86f;
            float amp;
            if (state == LISTENING) amp = 0.15f + level;
            else if (state == SPEAKING) amp = 0.6f;
            else if (state == THINKING) amp = 0.25f;
            else amp = 0.08f;
            bar.setColor(color);
            for (int i = 0; i < n; i++) {
                float s = (float) Math.abs(Math.sin(t * 5 + i * 0.55f));
                float shape = 0.5f + 0.5f * (float) Math.sin(i * Math.PI / (n - 1));
                float bh = 6 + amp * 70 * s * shape;
                float x = w * 0.15f + i * (w * 0.7f / (n - 1));
                canvas.drawRoundRect(x - bw / 2, baseY - bh / 2,
                        x + bw / 2, baseY + bh / 2, bw / 2, bw / 2, bar);
            }
            postInvalidateOnAnimation();
        }
    }
}
