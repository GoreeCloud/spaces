package com.goreecloud.spaces.qa;

import android.app.Activity;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;

/** Test only: draws over other apps, so a test can prove that Spaces hides such windows. */
public final class OverlayActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Context app = getApplicationContext();
        WindowManager.LayoutParams layout = new WindowManager.LayoutParams(600, 300,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.OPAQUE);
        layout.setTitle("SpacesQaOverlay");
        TextView text = new TextView(app);
        text.setText("QA overlay");
        app.getSystemService(WindowManager.class).addView(text, layout);
        finish();
    }
}
