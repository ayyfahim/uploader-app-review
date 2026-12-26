package up.app;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
/** Big, simple building blocks for every screen. */
final class Look {
  static final int BACK = 0xFFF6F7F5, INK = 0xFF1C2421, SOFT = 0xFF5B6661, GREEN = 0xFF1B8A5A, AMBER = 0xFFC46A00, LINE = 0xFFDDE2DE, NIGHT = 0xFF10201A;
  static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
  static GradientDrawable shape(int color, float radius) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(radius); return g; }
  static LinearLayout.LayoutParams at(Context c, int w, int h, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.topMargin = dp(c, top); p.gravity = Gravity.CENTER_HORIZONTAL; return p; }
  static TextView text(LinearLayout box, String t, int size, int color, boolean bold, int top) {
    TextView v = new TextView(box.getContext()); v.setText(t); v.setTextSize(size); v.setTextColor(color); v.setGravity(Gravity.CENTER_HORIZONTAL); v.setLineSpacing(0, 1.15f); if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
    box.addView(v, at(box.getContext(), -1, -2, top)); return v;
  }
  /** The big round sign on top: a tick, a "!" or a step number. */
  static void sign(LinearLayout box, String t, int color) {
    Context c = box.getContext(); TextView v = new TextView(c); v.setText(t); v.setTextSize(36); v.setTextColor(Color.WHITE); v.setTypeface(Typeface.DEFAULT_BOLD); v.setGravity(Gravity.CENTER); v.setIncludeFontPadding(false); v.setBackground(shape(color, dp(c, 60)));
    box.addView(v, at(c, dp(c, 80), dp(c, 80), 4));
  }
  static Button button(LinearLayout box, String t, Runnable r) {
    Context c = box.getContext(); Button b = new Button(c); b.setText(t); b.setAllCaps(false); b.setTextSize(20); b.setTypeface(Typeface.DEFAULT_BOLD); b.setTextColor(Color.WHITE); b.setBackground(shape(GREEN, dp(c, 16))); b.setStateListAnimator(null); b.setMinHeight(dp(c, 64)); b.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
    b.setOnClickListener(x -> { b.setAlpha(0.5f); r.run(); }); box.addView(b, at(c, -1, -2, 24)); return b;
  }
  /** A white card with short numbered lines or a note. */
  static void card(LinearLayout box, String t) {
    Context c = box.getContext(); TextView v = new TextView(c); v.setText(t); v.setTextSize(18); v.setTextColor(INK); v.setLineSpacing(0, 1.3f); GradientDrawable g = shape(Color.WHITE, dp(c, 16)); g.setStroke(dp(c, 1), LINE); v.setBackground(g); v.setPadding(dp(c, 20), dp(c, 16), dp(c, 20), dp(c, 16)); box.addView(v, at(c, -1, -2, 20));
  }
}
