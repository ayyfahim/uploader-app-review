package up.app;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
/** Ends the whole app for real, so nothing of it stays in memory. */
final class Bye { static void now() { new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!UploadService.busy) Process.killProcess(Process.myPid()); }, 300); } }
