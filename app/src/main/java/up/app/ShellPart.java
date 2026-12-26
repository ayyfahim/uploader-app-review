package up.app;
import android.os.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
/** This small part runs inside Shizuku with its power. It knows ONLY this fixed list of commands and has no internet code. */
public final class ShellPart extends Binder {
  static final String P = "my.uploader";
  static final String[] CMDS = {"settings get global wifi_on", "svc wifi enable", "svc wifi disable", "svc data enable", "svc data disable",
      /* 5 and 6 were Data Saver on/off. Never again: on Samsung it restarts adb, which kills Shizuku in the middle of the job. */ "true", "true", "cmd netpolicy get restrict-background",
      "cmd statusbar send-disable-flag notification-shade home recents", "cmd statusbar send-disable-flag none",
      "pm grant " + P + " android.permission.RECEIVE_SMS", "pm grant " + P + " android.permission.POST_NOTIFICATIONS",
      "appops set " + P + " SYSTEM_ALERT_WINDOW allow", "cmd deviceidle whitelist +" + P};
  public ShellPart() { }
  @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
    if (code == 16777115) { System.exit(0); return true; } // Shizuku's "please end" call
    if (code != 1) return super.onTransact(code, in, out, flags);
    String r;
    try {
      java.lang.Process p = new ProcessBuilder(CMDS[in.readInt()].split(" ")).redirectErrorStream(true).start(); p.getOutputStream().close();
      ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[2048]; int n; InputStream i = p.getInputStream(); while ((n = i.read(b)) > 0) o.write(b, 0, n);
      if (!p.waitFor(20, TimeUnit.SECONDS)) { p.destroyForcibly(); r = "error: too slow"; } else r = (p.exitValue() == 0 ? "ok " : "error ") + o.toString().trim();
    } catch (Exception e) { r = "error " + e; }
    out.writeString(r); return true;
  }
}
