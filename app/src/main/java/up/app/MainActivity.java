package up.app;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.WindowInsetsController;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;
import rikka.shizuku.Shizuku;
import up.BuildConfig;
/** Shows ONE thing at a time. Once set up, opening the app by hand does nothing: no internet, no switches. */
public final class MainActivity extends Activity {
  static final String SHIZUKU = "moe.shizuku.privileged.api";
  static volatile boolean open; private LinearLayout box; private ScrollView page; private Prefs p; private final Handler h = new Handler(Looper.getMainLooper()); private String drawn = ""; private volatile boolean working; private volatile String note = ""; private String typed;
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b); requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); p = new Prefs(this); page = new ScrollView(this); page.setBackgroundColor(Look.BACK); page.setFitsSystemWindows(true); page.setFillViewport(true); box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); int m = Look.dp(this, 24); box.setPadding(m, m, m, m); page.addView(box); setContentView(page);
    getWindow().setStatusBarColor(Look.BACK); getWindow().setNavigationBarColor(Look.BACK); int f = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; getWindow().getInsetsController().setSystemBarsAppearance(f, f);
  }
  @Override protected void onStart() { super.onStart(); open = true; h.post(tick); }
  @Override protected void onStop() { super.onStop(); open = false; h.removeCallbacks(tick); if (ready() && !UploadService.busy) { finishAndRemoveTask(); Bye.now(); } }
  @Override protected void onDestroy() { super.onDestroy(); if (!UploadService.busy) Bye.now(); }
  private final Runnable tick = new Runnable() { public void run() { draw(); h.postDelayed(this, 700); } };
  private boolean perms() { return checkSelfPermission("android.permission.RECEIVE_SMS") == 0 && android.provider.Settings.canDrawOverlays(this) && getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()); }
  private boolean ready() { return perms() && p.get("triggerKey") != null && p.get("refreshToken") != null && p.get("hold") == null && numberDone(); }
  private boolean numberDone() { return p.get("askNumber") == null || p.get(up.NumberStep.OK) != null; }
  private Intent shizuku() { return getPackageManager().getLaunchIntentForPackage(SHIZUKU); }
  private void draw() {
    boolean has = shizuku() != null, run = Switcher.running(), ok = Switcher.allowed(), hold = p.get("hold") != null, busy = UploadService.busy, code = p.get("triggerKey") != null; String sign = AndroidPhone.signInText;
    String state = has + "" + run + ok + perms() + code + (p.get("refreshToken") != null) + hold + busy + numberDone() + working + sign + note + p.get("last") + p.get("before"); if (state.equals(drawn)) return; drawn = state; box.removeAllViews();
    if (hold || (busy && !ready())) signIn(sign, busy, hold);
    else if (ready()) home(has, run, ok, busy);
    else setup(has, run, ok, code);
  }
  // ---------- every day ----------
  private void home(boolean has, boolean run, boolean ok, boolean busy) {
    if (busy) { big("…", Look.AMBER, "One moment", "The phone is being put back to normal."); return; }
    if (!run) {
      big("!", Look.AMBER, "Please turn on Shizuku", "Videos can't upload until it is on.");
      if (has) { Look.card(box, "1.  Tap the green button\n2.  Tap Start\n3.  Come back to this app"); Look.button(box, "Open Shizuku", () -> startActivity(shizuku())); }
      else Look.card(box, "Shizuku is missing from this phone. Please ask the person who set this up."); return;
    }
    if (!ok) { big("!", Look.AMBER, "One tap needed", "Shizuku needs your OK again."); Look.button(box, "Allow", () -> Shizuku.requestPermission(1)); return; }
    if (p.get("before") != null) { big("!", Look.AMBER, "Turn Wi-Fi back on", "The last upload could not do it by itself."); Look.button(box, "Turn Wi-Fi back on", () -> go("tidy")); return; }
    big("✓", Look.GREEN, "All good", "You don't need to do anything. Videos upload by themselves."); last();
    Look.text(box, "Channel: " + p.get("channel"), 18, Look.SOFT, false, 24); Look.text(box, "You can close this app.", 18, Look.SOFT, false, 6);
  }
  private void last() {
    String t = p.get("last"), at = p.get("lastAt"); if (t == null) return;
    Look.card(box, (at == null ? "Last upload" : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(Long.parseLong(at)))) + "\n" + t);
  }
  // ---------- once ----------
  private void setup(boolean has, boolean run, boolean ok, boolean code) {
    if (!ok) {
      if (!has) { step(1, "Install Shizuku", "It lets this app turn Wi-Fi off and on. Use version 13.5.4."); }
      else if (!run) { step(1, "Turn on Shizuku", "Open it and tap Start. Then come back here."); Look.button(box, "Open Shizuku", () -> startActivity(shizuku())); }
      else { step(1, "Allow Shizuku", "Tap the button, then tap \"Allow all the time\"."); Look.button(box, "Allow", () -> Shizuku.requestPermission(1)); }
    } else if (!perms()) { step(2, "Give permission", "One tap does everything."); Look.button(box, working ? "Working..." : "Give all permissions", this::grant); }
    else if (!code) {
      step(3, "Add your code", "Copy the whole code you were given. It starts with UP1. Then tap the button."); Look.button(box, "Paste the code", this::paste);
      if (BuildConfig.DEBUG) { EditText e = new EditText(this); e.setHint("Type the code (testing only)"); e.setMaxLines(2); box.addView(e); Look.button(box, "Save", () -> save(e.getText().toString())); }
    } else if (!numberDone()) {
      step(4, "This phone's number", "Type the number of the SIM in this phone. A test text will come by itself."); String was = p.get("number");
      EditText e = new EditText(this); e.setInputType(android.text.InputType.TYPE_CLASS_PHONE); e.setHint("017..."); e.setTextSize(28); e.setGravity(android.view.Gravity.CENTER); e.setText(typed != null ? typed : was == null ? "" : was.replaceFirst("^88", "")); e.setContentDescription("Phone number"); box.addView(e, Look.at(this, -1, -2, 20));
      Button ask = Look.button(box, "Check the number", () -> {
        typed = e.getText().toString(); String t = up.NumberStep.tidy(typed); if (t == null) { note = "That number is not right. It has 11 digits and starts with 01."; drawn = ""; return; }
        note = ""; p.put("number", t); go("number"); });
      e.setOnEditorActionListener((v, a, k) -> { if ((k == null || k.getAction() == 0) && !UploadService.busy) ask.performClick(); return true; }); // the tick on the keyboard does the same: the keyboard hides the button
      Look.text(box, "Wi-Fi turns off for a short time and comes back by itself.", 18, Look.SOFT, false, 16); if (note.isEmpty()) last();
    } else {
      step(p.get("askNumber") == null ? 4 : 5, "Connect YouTube", "You need a second phone that uses mobile data, not Wi-Fi.\n\nThis phone turns its Wi-Fi off by itself now."); Look.button(box, "Start", () -> { p.put("channel", null); UploadService.pageClosed = false; go("login"); }); last();
    }
  }
  private void signIn(String sign, boolean busy, boolean hold) {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("Go to:\\s+https?://(\\S+)\\s+Type this code:\\s+(\\S+)").matcher(sign);
    if (!busy) { big("!", Look.AMBER, "Not finished", "Wi-Fi is still off, to keep you safe. Close the Google page on the other phone first."); closed("I closed it"); return; }
    if (sign.startsWith("Connected to: ")) { big("✓", Look.GREEN, "YouTube is connected", sign.substring(14).split("\n")[0]); Look.card(box, "Now close the Google page on the other phone.\nThen tap the button."); closed("I closed it. Finish."); return; }
    if (m.find()) {
      step(p.get("askNumber") == null ? 4 : 5, "Use the other phone", "It must be on mobile data, not Wi-Fi."); Look.card(box, "1.  Open a private tab\n2.  Go to  " + m.group(1).replace("www.", "") + "\n3.  Type this code:"); Look.text(box, m.group(2), 40, Look.INK, true, 16);
      Look.card(box, "4.  Choose the channel's account\n5.  Tap Allow\n\nIf Google shows a warning: tap Advanced, then the \"Go to\" line.\n\nThis screen changes by itself."); TextView c = Look.text(box, "Stop, I will do this later", 18, Look.SOFT, false, 28); c.setPadding(0, 24, 0, 24); c.setOnClickListener(x -> new AlertDialog.Builder(this).setMessage("Did you close the Google page on the other phone?").setPositiveButton("Yes, stop", (d, w) -> UploadService.pageClosed = true).setNegativeButton("Go back", null).show()); return;
    }
    big("…", Look.GREEN, "One moment", sign.isEmpty() ? "Turning Wi-Fi off and mobile data on." : sign.split("\n")[0]);
  }
  private void closed(String t) { Look.button(box, t, () -> { if (UploadService.busy) UploadService.pageClosed = true; else { p.put("hold", null); go("tidy"); } }); }
  // ---------- small helpers ----------
  private void big(String s, int color, String title, String t) { Look.sign(box, s, color); Look.text(box, title, 30, Look.INK, true, 24); Look.text(box, t, 20, Look.SOFT, false, 10); }
  private void step(int n, String title, String t) { Look.text(box, "Step " + n, 18, Look.GREEN, true, 0); big("" + n, Look.GREEN, title, t); if (!note.isEmpty()) Look.text(box, note, 18, Look.AMBER, true, 16); } // above the button, so nobody misses it
  private void paste() {
    ClipboardManager c = getSystemService(ClipboardManager.class); ClipData d = c.getPrimaryClip(); CharSequence t = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(this);
    if (t == null || t.toString().trim().isEmpty()) { note = "Nothing is copied yet. Copy the code first."; drawn = ""; return; }
    if (save(t.toString())) c.clearPrimaryClip(); // the code is a secret, do not leave it lying around
  }
  private boolean save(String t) { String e = p.setup(t); note = e == null ? "" : e; drawn = ""; return e == null; }
  private void grant() {
    if (working) return; working = true;
    new Thread(() -> { Switcher s = new Switcher(getApplicationContext()); StringBuilder bad = new StringBuilder(); for (int n = 10; n <= 13; n++) { String r = s.run(n); if (r == null || !r.startsWith("ok")) bad.append("\n").append(ShellPart.CMDS[n]); } s.end(); note = bad.length() == 0 ? "" : "That did not work. Please try again.\n" + bad; working = false; }).start();
  }
  private void go(String job) { UploadService.busy = true; startForegroundService(new Intent(this, UploadService.class).putExtra("job", job)); }
}
