package up.app;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;
/** Talks to Shizuku, which is allowed to flip Wi-Fi and mobile data. Never call on the screen thread. Every call has a time limit. */
final class Switcher {
  private final Context c; private volatile IBinder part; private volatile boolean was; private Shizuku.UserServiceArgs args; private ServiceConnection con;
  private final ExecutorService one = Executors.newCachedThreadPool();
  Switcher(Context c) { this.c = c; }
  static boolean running() { try { return Shizuku.pingBinder(); } catch (RuntimeException e) { return false; } }
  static boolean allowed() { try { return running() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; } catch (RuntimeException e) { return false; } }
  private synchronized IBinder connect() throws InterruptedException {
    if (part != null && part.isBinderAlive()) return part;
    for (int i = 0; i < (was ? 4 : 60) && !running(); i++) Thread.sleep(500); // after a wake-up Shizuku needs a moment to find us
    if (!allowed()) return null;
    CountDownLatch l = new CountDownLatch(1);
    args = new Shizuku.UserServiceArgs(new ComponentName(c.getPackageName(), ShellPart.class.getName())).daemon(false).processNameSuffix("switch").tag("switch").version(up.BuildConfig.VERSION_CODE);
    con = new ServiceConnection() { public void onServiceConnected(ComponentName n, IBinder b) { part = b; l.countDown(); } public void onServiceDisconnected(ComponentName n) { part = null; } };
    new Handler(Looper.getMainLooper()).post(() -> { try { Shizuku.bindUserService(args, con); } catch (RuntimeException e) { l.countDown(); } });
    l.await(was ? 15 : 60, TimeUnit.SECONDS); if (part != null) was = true; return part; // it died during the job: do not keep the screen covered for long
  }
  /** Null = Shizuku did not do it (not running, not allowed, frozen). */
  String run(int n) {
    try {
      IBinder b = connect(); if (b == null) return null;
      return one.submit(() -> { Parcel in = Parcel.obtain(), out = Parcel.obtain(); try { in.writeInt(n); return b.transact(1, in, out, 0) ? out.readString() : null; } finally { in.recycle(); out.recycle(); } }).get(40, TimeUnit.SECONDS);
    } catch (ExecutionException | TimeoutException | RuntimeException e) { part = null; return null; } catch (InterruptedException e) { return null; }
  }
  void end() { if (args != null) try { Shizuku.unbindUserService(args, con, true); } catch (RuntimeException ignored) { } }
}
