package io.github.abdurazaaqmohammed.ui.main;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

import java.io.IOException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Displays the branded launch artwork on every launcher entry, then opens the
 * existing MainActivity. Permission checks remain in MainActivity unchanged.
 */
public final class SplashActivity extends Activity {

    private static final long SPLASH_DURATION_MS = 4000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable openMain = () -> {
        if (isFinishing() || isDestroyed()) return;
        Intent intent = new Intent(SplashActivity.this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
        overridePendingTransition(0, 0);
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        ImageView splash = new ImageView(this);
        splash.setScaleType(ImageView.ScaleType.CENTER_CROP);
        splash.setBackgroundColor(Color.BLACK);
        splash.setContentDescription(getString(R.string.app_name));
        play(splash);
        // A tap skips the animation.
        splash.setOnClickListener(view -> {
            handler.removeCallbacks(openMain);
            openMain.run();
        });
        setContentView(splash, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        handler.postDelayed(openMain, SPLASH_DURATION_MS);
    }

    /** Plays the loading animation of the chosen theme once; green for other themes. */
    private void play(ImageView view) {
        String theme = ThemeRegistry.getCurrentId(this);
        int res = BuiltInThemes.REDLINE_ID.equals(theme) ? R.drawable.splash_redline
                : BuiltInThemes.CYAN_ID.equals(theme) ? R.drawable.splash_cyan
                : BuiltInThemes.GOLD_ID.equals(theme) ? R.drawable.splash_gold
                : R.drawable.splash_hacker;
        try {
            Drawable art = ImageDecoder.decodeDrawable(
                    ImageDecoder.createSource(getResources(), res));
            view.setImageDrawable(art);
            if (art instanceof AnimatedImageDrawable animation) {
                animation.setRepeatCount(0);
                animation.start();
            }
        } catch (IOException e) {
            view.setImageResource(res);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(openMain);
        super.onDestroy();
    }
}
