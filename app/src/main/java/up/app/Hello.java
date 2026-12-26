package up.app;
import android.os.*;
import rikka.shizuku.ShizukuProvider;
/** Shizuku says hello here when it starts, which wakes the app for a moment. If there is no work, the app ends itself again. */
public final class Hello extends ShizukuProvider {
  private static final Handler H = new Handler(Looper.getMainLooper());
  /** Shizuku is back and something was left over from last time (it died in the middle)? Put the phone back now. */
  private void tidy() {
    Prefs p = new Prefs(getContext()); if (UploadService.busy || p.get("hold") != null || (p.get("before") == null && p.get("locked") == null)) return;
    UploadService.busy = true;
    try { getContext().startForegroundService(new android.content.Intent(getContext(), UploadService.class).putExtra("job", "tidy")); } catch (RuntimeException e) { UploadService.busy = false; }
  }
  private static final Runnable END = () -> { if (!UploadService.busy && !MainActivity.open) Bye.now(); };
  @Override public Bundle call(String method, String arg, Bundle extras) { Bundle b = super.call(method, arg, extras); H.removeCallbacks(END); if (new Prefs(getContext()).get("refreshToken") != null) { H.postDelayed(this::tidy, 3000); H.postDelayed(END, 5000); } /* not during set-up: Shizuku's question may be in front of us */ return b; }
}
