package com.m99.customwatchapp.notifications;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/** Scrollable detail view for a notification (opened only when user taps notification). */
public class NotificationDetailActivity extends AppCompatActivity {
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_BODY = "body";
    public static final String EXTRA_APP = "app";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        String app = getIntent().getStringExtra(EXTRA_APP);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String body = getIntent().getStringExtra(EXTRA_BODY);

        TextView appView = new TextView(this);
        appView.setTextSize(12);
        appView.setText(app != null ? app : "");
        root.addView(appView);

        TextView titleView = new TextView(this);
        titleView.setTextSize(16);
        titleView.setPadding(0, pad / 2, 0, pad / 2);
        titleView.setText(title != null ? title : "");
        root.addView(titleView);

        Bitmap pic = NotificationHelper.getLastPicture();
        if (pic != null) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setImageBitmap(pic);
            root.addView(iv);
        }

        TextView bodyView = new TextView(this);
        bodyView.setTextSize(14);
        bodyView.setTextIsSelectable(true);
        bodyView.setText(body != null ? body : "");
        root.addView(bodyView);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }
}
