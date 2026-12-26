package up.app;
import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.util.Log;
import up.*;
/** Lives only while one upload (or the one-time sign-in) is running, then ends the whole app. */
public final class UploadService extends Service {
  static volatile boolean tidying; private static String next;
  /** Keep a job for right after the clean-up. False = no clean-up is running, start it the normal way. */
  static synchronized boolean later(String job) { if (!tidying) return false; next = job; return true; }
  private static synchronized String tidyDone() { tidying = false; String n = next; next = null; return n; }
  static volatile boolean busy, pageClosed, numbering; private volatile Runner runner;
  @Override public IBinder onBind(Intent i) { return null; }
  @Override public int onStartCommand(Intent i, int flags, int id) {
    busy = true; NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("up", "Uploading", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(new NotificationChannel("bad", "Problems", NotificationManager.IMPORTANCE_DEFAULT));
    startForeground(1, new Notification.Builder(this, "up").setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(i != null && "number".equals(i.getStringExtra("job")) ? "Checking the number" : "Video is uploading").build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
    if (runner != null) return START_REDELIVER_INTENT;
    String job = i == null ? null : i.getStringExtra("job"); boolean again = (flags & START_FLAG_REDELIVERY) != 0, login = "login".equals(job), number = "number".equals(job) && !again, setup = login || number;
    boolean clean = job == null || again || job.equals("tidy"); tidying = clean; numbering = number;
    Prefs s = new Prefs(this); Switcher sw = new Switcher(this); AndroidPhone phone = new AndroidPhone(this, sw, () -> runner.stop(), !setup); Config cfg = s.config();
    SafeNet net = new SafeNet(phone, Prefs.test(this));
    runner = new Runner(phone, s, net, login ? new Login(cfg, s, phone::sleep, () -> pageClosed) : number ? new NumberStep(cfg, s, s.get("number"), phone::sleep) : new Uploader(cfg, s, getCacheDir(), System::currentTimeMillis));
    PowerManager.WakeLock w = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "up:job"); w.acquire(6 * 3600000L);
    new Thread(() -> {
      String last = null;
      try {
        String go = job;
        if (clean) { Log.i("UPL", "tidying up"); runner.restore(); last = again ? (s.get("before") == null ? "It was interrupted. The phone is back to normal." : "It was interrupted.") : null; go = tidyDone(); }
        if (go != null) { Runner.End e = runner.go(go); Log.i("UPL", "END " + e + " " + runner.message); last = words(e, runner.message, login, number); if (e != Runner.End.DONE && !setup) tell(nm, last); }
        if (s.get("before") != null || s.get("locked") != null) left(nm); else nm.cancel(3);
      } catch (RuntimeException e) { Log.e("UPL", "problem", e); last = "Problem: " + e; tell(nm, last); }
      finally { numbering = false; tidyDone(); if (last != null) { s.put("last", last); s.put("lastAt", "" + System.currentTimeMillis()); } sw.end(); busy = false; w.release(); new Handler(Looper.getMainLooper()).post(() -> { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); if (!MainActivity.open) Bye.now(); }); }
    }).start();
    return START_REDELIVER_INTENT;
  }
  /** A plain notification. It stays after the app is gone, so you know an upload did not happen. */
  private void tell(NotificationManager nm, String t) { nm.notify(2, new Notification.Builder(this, "bad").setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Video was not uploaded").setContentText(t).setStyle(new Notification.BigTextStyle().bigText(t)).build()); }
  private void left(NotificationManager nm) {
    String t = "Tap here and turn Wi-Fi on and mobile data off. Then open the Uploader app, it shows you what to do.";
    nm.notify(3, new Notification.Builder(this, "bad").setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("Wi-Fi may still be off").setContentText(t).setStyle(new Notification.BigTextStyle().bigText(t))
        .setContentIntent(PendingIntent.getActivity(this, 3, new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS), PendingIntent.FLAG_IMMUTABLE)).build());
  }
  private static String words(Runner.End e, String m, boolean login, boolean number) {
    switch (e) {
      case DONE: return number ? "The number is correct." : login ? "YouTube is connected." : m.contains("\"warning\":\"\"") ? "The video was uploaded." : "The video was uploaded, but one small part did not work (picture or playlist).";
      case NO_HELPER: return "Shizuku is off. Open the Uploader app, it shows you how to turn it on.";
      case NO_DATA: return "There was no mobile data. Check that this phone's SIM has data left.";
      case STOPPED: return number ? "It was stopped. Please try again." : "You stopped it. The video was not uploaded.";
      default: return login || number ? m : "It did not work. Tell the person who set this up:\n" + m;
    }
  }
  /** Android 15+: the system limits this kind of work to 6 hours. Stop safely instead of being cut off. */
  public void onTimeout(int id, int type) { Runner r = runner; if (r != null) r.stop(); }
}
