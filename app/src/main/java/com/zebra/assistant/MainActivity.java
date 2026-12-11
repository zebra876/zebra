package com.zebra.assistant;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#050B1A"));
        root.setPadding(48, 48, 48, 48);

        TextView title = new TextView(this);
        title.setText("ZEBRA");
        title.setTextColor(Color.parseColor("#00E5FF"));
        title.setTextSize(44);
        title.setGravity(Gravity.CENTER);

        TextView info = new TextView(this);
        info.setText("Phase 1 foundation OK\n\nPhone: "
                + Build.MANUFACTURER + " " + Build.MODEL
                + "\nAndroid: " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")");
        info.setTextColor(Color.parseColor("#7FD8FF"));
        info.setTextSize(16);
        info.setGravity(Gravity.CENTER);
        info.setPadding(0, 48, 0, 0);

        root.addView(title);
        root.addView(info);
        setContentView(root);
    }
}
