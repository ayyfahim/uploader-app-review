package up.app;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import java.util.regex.*;
/** The "don't touch" screen with a progress bar. */
final class Cover extends LinearLayout {
  private final TextView title, percent, step, hold; private final ProgressBar bar;
  Cover(Context c) {
    super(c); setOrientation(VERTICAL); setGravity(Gravity.CENTER); setBackgroundColor(Look.NIGHT); int m = Look.dp(c, 28); setPadding(m, m, m, m); setKeepScreenOn(true);
    title = Look.text(this, "Please don't touch the phone", 32, Color.WHITE, true, 0);
    Look.text(this, "A video is uploading", 22, 0xFFB9CCC3, false, 12);
    percent = Look.text(this, "", 56, Color.WHITE, true, 40);
    bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(100); bar.setProgressTintList(ColorStateList.valueOf(0xFF4CCB8F)); bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF6E8279)); bar.setIndeterminateTintList(ColorStateList.valueOf(0xFF4CCB8F)); bar.setIndeterminate(true); bar.setScaleY(2.5f);
    addView(bar, Look.at(c, -1, Look.dp(c, 16), 12));
    step = Look.text(this, "Getting ready", 20, 0xFFB9CCC3, false, 16);
    Look.text(this, "This screen goes away by itself when it is done.", 18, 0xFFB9CCC3, false, 48);
    hold = Look.text(this, "Need the phone? Press and hold here for 5 seconds.", 18, Color.WHITE, false, 16);
  }
  /** Getting the video is the first half, sending it is the second half. */
  void show(String t) {
    Matcher m = Pattern.compile("(Getting the video|Sending to YouTube) (\\d+)%").matcher(t);
    if (!m.find()) return;
    boolean send = m.group(1).startsWith("Send"); int n = Integer.parseInt(m.group(2)) / 2 + (send ? 50 : 0);
    bar.setIndeterminate(false); bar.setProgress(n); percent.setText(n + "%"); step.setText(n >= 100 ? "Almost done" : send ? "Sending it to YouTube" : "Getting the video");
  }
  void holding(int left) { hold.setText(left > 0 ? "Keep holding... " + left : "Need the phone? Press and hold here for 5 seconds."); }
  void stopping() { title.setText("Stopping..."); hold.setText("One moment. The phone is being put back."); }
}
