package up.app;
import android.content.Context;
import android.graphics.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import up.*;
final class AndroidPhone implements Phone {
  private final Context c; private final Switcher h; private final ConnectivityManager cm; private final WifiManager wm; private final WindowManager win;
  private final Handler ui = new Handler(Looper.getMainLooper()); private final Runnable onStop; private final boolean useCover; static volatile String signInText = ""; // shown by MainActivity during sign-in
  private volatile Network cell; private ConnectivityManager.NetworkCallback cb; private Cover cover; private String last = "", shown = "";
  AndroidPhone(Context c, Switcher h, Runnable onStop, boolean useCover) { this.useCover = useCover; this.c = c; this.h = h; this.onStop = onStop; cm = c.getSystemService(ConnectivityManager.class); wm = c.getSystemService(WifiManager.class); win = c.getSystemService(WindowManager.class); }
  private boolean run(int n) { String o = h.run(n); Log.i("UPL", ShellPart.CMDS[n] + " -> " + (o == null ? "NO HELPER" : o.trim())); return o != null && o.startsWith("ok"); }
  /** Ask it to do a real job. Shizuku 13.6.0 can say "running" while it is frozen, so its word is not enough. */
  public boolean helperAlive() {
    for (int i = 0; i < 3; i++) { String o = h.run(7); if (o != null && o.startsWith("ok") && o.contains("abled")) return true; if (!Switcher.running()) return false; Log.i("UPL", "Shizuku was too slow, trying again"); SystemClock.sleep(2000); }
    return false;
  }
  public boolean wifiOn() { return wm.getWifiState() != WifiManager.WIFI_STATE_DISABLED; } // "turning off" still counts as ON
  public boolean mobileOn() { return c.getSystemService(android.telephony.TelephonyManager.class).isDataEnabled(); } // asks the phone itself, right for two-SIM phones too
  public void setWifi(boolean on) { run(on ? 1 : 2); }
  public void setMobile(boolean on) { run(on ? 3 : 4); }
  public boolean othersQuiet() { return false; }
  public void quietOthers(boolean on) { } // Data Saver kills Shizuku on Samsung, see ShellPart
  public void holdCell() {
    if (cb != null) return;
    cb = new ConnectivityManager.NetworkCallback() {
      @Override public void onAvailable(Network n) { cell = n; }
      @Override public void onLost(Network n) { if (n.equals(cell)) cell = null; }
    };
    cm.requestNetwork(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb);
  }
  public void dropCell() { if (cb != null) { cm.unregisterNetworkCallback(cb); cb = null; } cell = null; }
  public Gate.State state() {
    Gate.State s = new Gate.State(); s.wifiSwitchOn = wifiOn();
    for (Network n : cm.getAllNetworks()) {
      NetworkCapabilities k = cm.getNetworkCapabilities(n); if (k == null) continue;
      if (k.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) s.vpn = true;
      else if (!k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) s.otherInternet = true;
      else if (n.equals(cell)) { s.cellPresent = true; s.cellWorks = k.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) || (BuildConfig.DEBUG && Prefs.test(c)); }
    }
    String w = "" + Gate.why(s); if (!w.equals(last)) { last = w; Log.i("UPL", "gate: " + (w.equals("null") ? "SAFE" : w)); }
    return s;
  }
  public HttpURLConnection openOnCell(URL u) throws IOException { Network n = cell; if (n == null) throw new IOException("no mobile data"); return (HttpURLConnection) n.openConnection(u, java.net.Proxy.NO_PROXY); }
  /** Covers everything. Hold a finger down for 5 seconds to stop safely (for example for a phone call). */
  public void screen(String t) {
    if (t != null && t.equals(shown)) return; shown = t;
    if (!useCover) { signInText = t == null ? "" : t.replace("Video is uploading, don't touch", "").trim(); return; }
    if (t == null && run(9)) new Prefs(c).put("locked", null);
    ui.post(() -> {
      if (t == null) { if (cover != null) { win.removeViewImmediate(cover); cover = null; Log.i("UPL", "cover off"); } return; }
      if (cover == null) {
        if (!Settings.canDrawOverlays(c)) return;
        cover = new Cover(c); long[] down = {0}; // when the finger went down; 0 = not holding, -1 = already stopping
        Runnable stop = () -> { if (cover == null || down[0] <= 0) return; down[0] = -1; Log.i("UPL", "held for 5 seconds"); cover.stopping(); new Thread(onStop).start(); };
        Runnable count = new Runnable() { public void run() { if (cover == null || down[0] <= 0) return; cover.holding((int) Math.max(1, 5 - (SystemClock.uptimeMillis() - down[0]) / 1000)); ui.postDelayed(this, 1000); } };
        // Goes by the real time the finger was down, so a slow phone does not need a longer press.
        cover.setOnTouchListener((v, e) -> {
          int a = e.getAction();
          if (a == MotionEvent.ACTION_DOWN && down[0] == 0) { down[0] = e.getEventTime(); ui.postAtTime(stop, down[0] + 5000); count.run(); }
          else if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && down[0] > 0) { if (a == MotionEvent.ACTION_UP && e.getEventTime() - down[0] >= 5000) stop.run(); else { down[0] = 0; cover.holding(0); } ui.removeCallbacks(stop); ui.removeCallbacks(count); }
          return true;
        });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.OPAQUE);
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0); // cover the top and bottom bars too
        win.addView(cover, p); new Prefs(c).put("locked", "1"); new Thread(() -> run(8)).start(); // also lock the pull-down menu, home and recents
        Log.i("UPL", "cover on");
      }
      cover.show(t);
    });
  }
  public long now() { return SystemClock.elapsedRealtime(); }
  public void sleep(long ms) { SystemClock.sleep(ms); }
}
