package com.goreecloud.spaces.qa;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Synthetic counter only. No network, storage sharing, or real user data. */
public final class CounterActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences prefs = getSharedPreferences("fixture", MODE_PRIVATE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 96, 48, 48);
        TextView value = new TextView(this);
        value.setTextSize(24);
        value.setText("QA counter: " + prefs.getInt("count", 0));
        layout.addView(value);
        Button increment = new Button(this);
        increment.setText("Increment");
        increment.setOnClickListener(v -> {
            int next = prefs.getInt("count", 0) + 1;
            if (prefs.edit().putInt("count", next).commit()) {
                value.setText("QA counter: " + next);
            }
        });
        layout.addView(increment);
        setContentView(layout);
    }
}
