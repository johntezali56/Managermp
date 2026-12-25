package io.github.abdurazaaqmohammed.ui.common.theme;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;

import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.shape.MaterialShapeDrawable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;

/**
 * Puts the theme's dimmed artwork behind a screen. Panels painted in the plain
 * surface color are made see-through; cards, dialogs and the sidebar stay solid.
 */
public final class DarknetBackdrop {
    private static final int MAX_VIEWS = 2000;

    public static void attach(Activity activity) {
        int image = imageFor(ThemeRegistry.getCurrentId(activity));
        if (image == 0 || ThemePacks.active(activity) != null) return;
        View content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        Bitmap art = BitmapFactory.decodeResource(activity.getResources(), image);
        if (art == null) return;
        content.setBackground(new CenterCrop(art));
        int surface = color(activity, com.google.android.material.R.attr.colorSurface);
        int window = color(activity, android.R.attr.colorBackground);
        // Screens add and recycle views after creation, so look again after each layout.
        content.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (content instanceof ViewGroup) {
                clear((ViewGroup) content, surface, window, new int[1]);
            }
        });
    }

    private static int imageFor(String themeId) {
        if (BuiltInThemes.HACKER_ID.equals(themeId)) return R.drawable.bg_hacker;
        if (BuiltInThemes.REDLINE_ID.equals(themeId)) return R.drawable.bg_redline;
        if (BuiltInThemes.CYAN_ID.equals(themeId)) return R.drawable.bg_cyan;
        if (BuiltInThemes.GOLD_ID.equals(themeId)) return R.drawable.bg_gold;
        return 0;
    }

    private static int color(Activity activity, int attr) {
        TypedValue value = new TypedValue();
        return activity.getTheme().resolveAttribute(attr, value, true) ? value.data : 0;
    }

    private static void clear(ViewGroup parent, int surface, int window, int[] seen) {
        for (int i = 0; i < parent.getChildCount() && seen[0] < MAX_VIEWS; i++) {
            View child = parent.getChildAt(i);
            seen[0]++;
            // A sidebar slides over other content, so it has to stay solid.
            if (parent instanceof DrawerLayout
                    && ((DrawerLayout.LayoutParams) child.getLayoutParams()).gravity != Gravity.NO_GRAVITY) {
                continue;
            }
            Drawable background = child.getBackground();
            if (background instanceof ColorDrawable) {
                int color = ((ColorDrawable) background).getColor();
                if (color == surface || color == window) child.setBackground(null);
            } else if (background instanceof MaterialShapeDrawable) {
                MaterialShapeDrawable shape = (MaterialShapeDrawable) background;
                if (shape.getFillColor() != null && shape.getFillColor().getDefaultColor() == surface) {
                    child.setBackground(null);
                }
            }
            if (child instanceof ViewGroup) clear((ViewGroup) child, surface, window, seen);
        }
    }

    /** Fills the area without stretching the picture. */
    private static final class CenterCrop extends Drawable {
        private final Bitmap art;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

        CenterCrop(Bitmap art) {
            this.art = art;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect area = getBounds();
            float scale = Math.max(area.width() / (float) art.getWidth(),
                    area.height() / (float) art.getHeight());
            canvas.save();
            canvas.clipRect(area);
            canvas.translate(area.exactCenterX() - art.getWidth() * scale / 2f,
                    area.exactCenterY() - art.getHeight() * scale / 2f);
            canvas.scale(scale, scale);
            canvas.drawBitmap(art, 0, 0, paint);
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    private DarknetBackdrop() {
    }
}
