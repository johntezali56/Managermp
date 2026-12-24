package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;

/** Launch screen: a busy terminal scrolling behind a large DARKNET title. */
final class TerminalSplashView extends View {
    private static final long LINE_MS = 45L;
    private static final String[] COMMANDS = {
            "root@darknet:~# ./boot --stealth", "[ OK ] mounting /data/darknet",
            "[ OK ] loading kernel modules", "scanning classes.dex ........ done",
            "decompiling resources.arsc", "root@darknet:~# apktool d target.apk",
            "[ OK ] smali engine online", "handshake 0x7F3A91C4 accepted",
            "injecting toolchain: dex arsc axml elf", "[WARN] unsigned module skipped",
            "root@darknet:~# ssh ghost@10.0.0.7", "decrypting keystore ......... done",
            "[ OK ] file manager ready", "tracing syscalls pid=1337",
            "root@darknet:~# logcat -b all", "[ OK ] shell attached",
    };

    private final Paint log = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint panel = new Paint();
    private final String[] lines = new String[160];
    private final long start = SystemClock.uptimeMillis();
    private final int accent;
    private final float density;

    TerminalSplashView(Context context, String themeId) {
        super(context);
        accent = BuiltInThemes.REDLINE_ID.equals(themeId) ? 0xFFFF4556
                : BuiltInThemes.SYNTHWAVE_ID.equals(themeId) ? 0xFFFF4FD8 : 0xFF00FF66;
        density = context.getResources().getDisplayMetrics().density;
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(11 * density);
        title.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        title.setTextAlign(Paint.Align.CENTER);
        panel.setColor(0xD8000000);
        Random random = new Random(7);
        for (int i = 0; i < lines.length; i++) {
            lines[i] = i % 3 == 2
                    ? String.format("%08x  %08x %08x %08x", i * 64, random.nextInt(),
                            random.nextInt(), random.nextInt())
                    : COMMANDS[random.nextInt(COMMANDS.length)];
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long elapsed = SystemClock.uptimeMillis() - start;
        canvas.drawColor(0xFF000000);

        float step = 15 * density;
        int rows = (int) (getHeight() / step) + 1;
        int newest = Math.min(lines.length - 1, rows / 2 + (int) (elapsed / LINE_MS));
        log.setColor(accent);
        for (int row = 0; row < rows && newest - row >= 0; row++) {
            int shown = Math.min(newest + 1, rows);
            log.setAlpha(row == 0 ? 210 : 110);
            canvas.drawText(lines[newest - row], 10 * density,
                    (shown - row) * step, log);
        }

        float middle = getHeight() / 2f;
        canvas.drawRect(0, middle - 62 * density, getWidth(), middle + 62 * density, panel);
        title.setColor(accent);
        title.setTextSize(Math.min(52 * density, getWidth() / 6f));
        title.setShadowLayer(18 * density, 0, 0, accent);
        canvas.drawText("DARKNET", getWidth() / 2f, middle + 8 * density, title);
        title.setShadowLayer(0, 0, 0, 0);
        title.setTextSize(13 * density);
        String cursor = (elapsed / 400) % 2 == 0 ? "_" : " ";
        canvas.drawText("> access granted" + cursor, getWidth() / 2f, middle + 40 * density, title);

        postInvalidateDelayed(LINE_MS);
    }
}
