package up;
import java.io.IOException;
/** The whole trip: switch to mobile data, prove it, upload, switch back. */
public final class Runner {
  public enum End { DONE, NO_HELPER, NO_DATA, STOPPED, FAILED }
  /** moved = total bytes moved so far. Only going past the best so far counts as progress, a retry does not. */
  public interface Progress { void tick(String text, long moved); }
  public interface Work { String run(String job, SafeNet net, Progress p) throws IOException, Fatal; }
  static final long LIMIT = 5 * 60000L, STEP = 2000;
  private final Phone p; private final Store s; private final SafeNet net; private final Work work;
  private volatile boolean stop; private long lastProgress, best;
  public String message = "";
  public Runner(Phone p, Store s, SafeNet net, Work w) { this.p = p; this.s = s; this.net = net; this.work = w; }
  public void stop() { stop = true; net.lock(); }

  public End go(String job) {
    if (!p.helperAlive()) { message = "The switch helper is not running. Nothing was changed."; return End.NO_HELPER; }
    if (s.get("before") == null) s.put("before", (p.wifiOn() ? "1" : "0") + (p.mobileOn() ? "1" : "0") + (p.othersQuiet() ? "1" : "0"));
    End end = End.FAILED;
    try {
      p.screen("Video is uploading, don't touch");
      p.setWifi(false); p.quietOthers(true); p.setMobile(true); p.holdCell();
      end = loop(job);
      // Finished: always mobile data off, Wi-Fi on. Not finished: back to how it was before.
      if (end == End.DONE) s.put("before", "10" + s.get("before").charAt(2));
    } catch (RuntimeException e) { message = "Unexpected problem: " + e; }
    finally { restore(); }
    return end;
  }
  private End loop(String job) {
    lastProgress = p.now(); best = 0;
    while (true) {
      if (!waitSafe()) return stop ? End.STOPPED : End.NO_DATA;
      net.unlock();
      if (stop) { net.lock(); return End.STOPPED; }
      try { message = work.run(job, net, (t, moved) -> { if (moved > best) { best = moved; lastProgress = p.now(); } p.screen("Video is uploading, don't touch\n" + t); }); return End.DONE; }
      catch (Fatal f) { message = f.getMessage(); return End.FAILED; }
      catch (IOException e) { message = "" + e.getMessage(); }
      finally { net.lock(); }
      p.sleep(STEP);
    }
  }
  /** Needs two good checks in a row. Gives up when nothing has moved for 5 minutes. */
  private boolean waitSafe() {
    int good = 0;
    while (!stop) {
      if (p.now() - lastProgress >= LIMIT) { if (message.isEmpty()) message = "" + Gate.why(p.state()); return false; }
      if (p.wifiOn()) p.setWifi(false);
      if (!p.mobileOn()) p.setMobile(true);
      good = Gate.why(p.state()) == null ? good + 1 : 0;
      if (good >= 2) return true;
      p.sleep(STEP);
    }
    return false;
  }
  /** Lock the internet door FIRST, only then touch the switches. Also used to tidy up after a crash. */
  public void restore() {
    net.lock();
    if (s.get("hold") != null) return; // a YouTube sign-in page may still be open: Wi-Fi must stay off until the user says it is closed
    String b = s.get("before");
    try {
      if (b != null) {
        p.dropCell();
        if (b.charAt(1) == '0') p.setMobile(false);
        p.quietOthers(b.charAt(2) == '1');
        if (b.charAt(0) == '1') p.setWifi(true);
        boolean ok = true;
        for (int i = 0; i < 10; i++) { ok = p.wifiOn() == (b.charAt(0) == '1') && p.mobileOn() == (b.charAt(1) == '1'); if (ok) break; p.sleep(1000); }
        if (ok) s.put("before", null); else message += " Could not put Wi-Fi/mobile data back. Please switch them by hand.";
      }
    } finally { p.screen(null); }
  }
}
