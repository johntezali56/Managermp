package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;

/** Launch screen: the artwork that matches the theme above a filling progress bar. */
final class DarknetSplashView extends View {
    private final Bitmap art;
    private final String caption;
    private final int accent;
    private final long duration;
    private final long start = SystemClock.uptimeMillis();
    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF box = new RectF();

    /** Themes without their own artwork use the green one. */
    DarknetSplashView(Context context, String themeId, long duration) {
        super(context);
        this.duration = duration;
        density = context.getResources().getDisplayMetrics().density;
        int image = R.drawable.splash_hacker;
        String text = "INITIALIZING SYSTEM...";
        int color = 0xFF16E76D;
        if (BuiltInThemes.REDLINE_ID.equals(themeId)) {
            image = R.drawable.splash_redline;
            text = "BREACHING FIREWALL...";
            color = 0xFFEF1A33;
        } else if (BuiltInThemes.CYAN_ID.equals(themeId)) {
            image = R.drawable.splash_cyan;
            text = "DECRYPTING NODES...";
            color = 0xFF3BD7F5;
        } else if (BuiltInThemes.GOLD_ID.equals(themeId)) {
            image = R.drawable.splash_gold;
            text = "ROOT ACCESS GRANTED...";
            color = 0xFFE0BA6E;
        }
        art = BitmapFactory.decodeResource(context.getResources(), image);
        caption = text;
        accent = color;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        canvas.drawColor(0xFF000000);

        if (art != null) {
            float scale = Math.min(width / art.getWidth(), height * 0.78f / art.getHeight());
            float w = art.getWidth() * scale;
            float h = art.getHeight() * scale;
            float left = (width - w) / 2f;
            float top = Math.max(0, height * 0.45f - h / 2f);
            box.set(left, top, left + w, top + h);
            canvas.drawBitmap(art, null, box, paint);
        }

        float progress = Math.min(1f, (SystemClock.uptimeMillis() - start) / (float) duration);
        float barWidth = Math.min(width * 0.62f, 320 * density);
        float barLeft = (width - barWidth) / 2f;
        float barTop = height * 0.86f;
        float barHeight = 10 * density;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(accent);
        box.set(barLeft, barTop, barLeft + barWidth, barTop + barHeight);
        canvas.drawRoundRect(box, barHeight, barHeight, paint);

        paint.setStyle(Paint.Style.FILL);
        float inset = 2.5f * density;
        box.set(barLeft + inset, barTop + inset,
                barLeft + inset + (barWidth - 2 * inset) * progress, barTop + barHeight - inset);
        canvas.drawRoundRect(box, barHeight, barHeight, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(13 * density);
        canvas.drawText(caption, width / 2f, barTop + barHeight + 22 * density, paint);

        if (progress < 1f) postInvalidateOnAnimation();
    }
}
