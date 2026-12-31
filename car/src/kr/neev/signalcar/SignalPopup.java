package kr.neev.signalcar;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import kr.neev.link.SignalArt;
import kr.neev.link.Styles;

/** Main-thread display only. Supports saved drag-and-drop position while keeping touch-through during driving. */
public final class SignalPopup {
    // On the Gen5W map the centred clock occupies the upper 76 px.
    private static final int HEIGHT = 76;
    private static final String PREFS = "link";
    private static final String KEY_HAS_POS = "has_popup_pos";
    private static final String KEY_X = "popup_x";
    private static final String KEY_Y = "popup_y";

    private final Context context;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final SignalArt view;
    private WindowManager.LayoutParams currentParams;
    private boolean attached;

    // Active drag-picker overlay views (null when not picking).
    private static SignalArt dragView;
    private static LinearLayout dragBar;

    public SignalPopup(Context context) {
        this.context = context;
        this.windows = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.view = new SignalArt(context);
    }

    private WindowManager.LayoutParams makeParams(boolean touchable) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (!touchable) {
            flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, HEIGHT,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                flags, PixelFormat.TRANSLUCENT);
        if (prefs.getBoolean(KEY_HAS_POS, false)) {
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.x = prefs.getInt(KEY_X, 0);
            params.y = prefs.getInt(KEY_Y, 88);
        } else {
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.x = 0;
            params.y = 88;
        }
        params.setTitle("NEEV Signal");
        return params;
    }

    public boolean show(String lights, int seconds, int style) {
        if (windows == null || !view.update(lights, seconds, style)) {
            hide();
            return false;
        }
        if (attached) {
            // Re-apply saved position if updated while visible.
            WindowManager.LayoutParams next = makeParams(false);
            if (currentParams == null || currentParams.gravity != next.gravity
                    || currentParams.x != next.x || currentParams.y != next.y) {
                currentParams = next;
                try {
                    windows.updateViewLayout(view, currentParams);
                } catch (RuntimeException ignored) {
                }
            }
            return true;
        }

        currentParams = makeParams(false);
        view.setVisibility(View.VISIBLE);
        try {
            windows.addView(view, currentParams);
            attached = true;
            return true;
        } catch (RuntimeException e) {
            view.setVisibility(View.GONE);
            return false;
        }
    }

    public void hide() {
        if (!attached) return;
        view.setVisibility(View.GONE);
        attached = false;
        try {
            windows.removeViewImmediate(view);
        } catch (IllegalArgumentException ignored) {
            // The system may already have removed the window.
        }
    }

    public static View preview(Context context, String lights, int seconds) {
        SignalArt sample = new SignalArt(context);
        sample.update(lights, seconds, Styles.DEFAULT);
        return sample;
    }

    /** Dismiss any active drag-positioning overlay. */
    public static void dismissPicker(Context context) {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (dragView != null) {
            try { wm.removeViewImmediate(dragView); } catch (RuntimeException ignored) {}
            dragView = null;
        }
        if (dragBar != null) {
            try { wm.removeViewImmediate(dragBar); } catch (RuntimeException ignored) {}
            dragBar = null;
        }
    }

    /** Opens a draggable sample signal overlay + bottom Save/Reset/Cancel bar. */
    public static void startPositionPicker(final Activity activity) {
        final WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return;
        dismissPicker(activity);

        final SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        final int screenW = dm.widthPixels;
        final int screenH = dm.heightPixels;

        SignalReceiver live = SignalReceiver.instance;
        int style = (live != null && !live.connectedAddress().isEmpty())
                ? live.selectedStyle : Styles.DEFAULT;

        final SignalArt sample = new SignalArt(activity);
        sample.update("arrow+green", 15, style);

        final WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, HEIGHT,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        if (sp.getBoolean(KEY_HAS_POS, false)) {
            p.x = sp.getInt(KEY_X, Math.max(0, (screenW - 260) / 2));
            p.y = sp.getInt(KEY_Y, 88);
        } else {
            p.x = Math.max(0, (screenW - 260) / 2);
            p.y = 88;
        }
        p.setTitle("NEEV Signal Drag");

        final float[] startTouch = new float[2];
        final int[] startPos = new int[2];

        sample.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent ev) {
                int action = ev.getAction();
                if (action == MotionEvent.ACTION_DOWN) {
                    startTouch[0] = ev.getRawX();
                    startTouch[1] = ev.getRawY();
                    startPos[0] = p.x;
                    startPos[1] = p.y;
                    return true;
                }
                if (action == MotionEvent.ACTION_MOVE) {
                    int nx = startPos[0] + Math.round(ev.getRawX() - startTouch[0]);
                    int ny = startPos[1] + Math.round(ev.getRawY() - startTouch[1]);
                    int maxX = Math.max(0, screenW - Math.max(80, v.getWidth()));
                    int maxY = Math.max(0, screenH - HEIGHT);
                    p.x = Math.max(0, Math.min(maxX, nx));
                    p.y = Math.max(0, Math.min(maxY, ny));
                    try { wm.updateViewLayout(sample, p); } catch (RuntimeException ignored) {}
                    return true;
                }
                return false;
            }
        });

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(24, 16, 24, 16);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(0xe60d1b2a);
        barBg.setCornerRadius(20);
        bar.setBackground(barBg);

        TextView hint = new TextView(activity);
        hint.setText("신호등을 끌어 원하는 위치에 놓으세요  ");
        hint.setTextColor(0xfff4f8ff);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_PX, 22);
        bar.addView(hint);

        Button saveBtn = makeBarButton(activity, "이 위치에 저장", 0xff67ebc9, 0xff09131f);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit().putBoolean(KEY_HAS_POS, true)
                        .putInt(KEY_X, p.x)
                        .putInt(KEY_Y, p.y)
                        .apply();
                dismissPicker(activity);
                Toast.makeText(activity, "위치 저장 완료 (" + p.x + ", " + p.y + ")", Toast.LENGTH_SHORT).show();
            }
        });
        bar.addView(saveBtn, barBtnParams(12));

        Button resetBtn = makeBarButton(activity, "기본 위치", 0xff233c55, 0xfff4f8ff);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sp.edit().putBoolean(KEY_HAS_POS, false)
                        .remove(KEY_X).remove(KEY_Y)
                        .apply();
                dismissPicker(activity);
                Toast.makeText(activity, "기본 위치(가운데 위)로 복원했습니다.", Toast.LENGTH_SHORT).show();
            }
        });
        bar.addView(resetBtn, barBtnParams(10));

        Button cancelBtn = makeBarButton(activity, "취소", 0xff3b2c2c, 0xffffd1d1);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dismissPicker(activity);
            }
        });
        bar.addView(cancelBtn, barBtnParams(10));

        WindowManager.LayoutParams bp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        bp.y = 40;
        bp.setTitle("NEEV Signal Bar");

        try {
            wm.addView(sample, p);
            dragView = sample;
            wm.addView(bar, bp);
            dragBar = bar;
            // Move activity to background so user can align against AA / map screen directly.
            activity.moveTaskToBack(true);
        } catch (RuntimeException e) {
            dismissPicker(activity);
            Toast.makeText(activity, "오버레이 권한을 확인해 주세요.", Toast.LENGTH_LONG).show();
        }
    }

    private static Button makeBarButton(Context ctx, String label, int bgColor, int textColor) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, 21);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(22, 10, 22, 10);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bgColor);
        d.setCornerRadius(12);
        b.setBackground(d);
        return b;
    }

    private static LinearLayout.LayoutParams barBtnParams(int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = leftMargin;
        return lp;
    }
}
