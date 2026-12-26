package up;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
/** The ONLY door to the internet. Starts locked. Checks the Gate before every request and every piece sent. */
public final class SafeNet {
  public static final class Unsafe extends IOException { Unsafe(String m) { super("BLOCKED: " + m); } }
  // Never keep or reuse a connection: nothing may stay open once a step is over.
  static { System.setProperty("http.keepAlive", "false"); }
  private final Phone phone; private final boolean allowHttp;
  private final Set<HttpURLConnection> open = new HashSet<>();
  private boolean locked = true; private long lastCheck; int everyMs = 200;
  public SafeNet(Phone p, boolean allowHttp) { phone = p; this.allowHttp = allowHttp; }
  public synchronized void unlock() { locked = false; }
  public void lock() {
    HttpURLConnection[] all;
    synchronized (this) { locked = true; all = open.toArray(new HttpURLConnection[0]); open.clear(); }
    for (HttpURLConnection c : all) try { c.disconnect(); } catch (RuntimeException ignored) { }
  }
  public void check() throws Unsafe {
    synchronized (this) { if (locked) throw new Unsafe("locked"); }
    String why = Gate.why(phone.state());
    if (why != null) { lock(); throw new Unsafe(why); }
  }
  /** For use while a file is flowing: a full check, at most 5 times a second. (The connection itself is tied to mobile data all the time.) */
  public void checkOften() throws Unsafe {
    synchronized (this) { if (locked) throw new Unsafe("locked"); }
    long n = System.nanoTime(); if (everyMs > 0 && n - lastCheck < everyMs * 1000000L) return;
    check(); lastCheck = System.nanoTime();
  }
  public HttpURLConnection open(String method, String url) throws IOException {
    check();
    URL u = new URL(url);
    if (!u.getProtocol().equals("https") && !allowHttp) throw new Unsafe("not https");
    HttpURLConnection c = phone.openOnCell(u);
    c.setInstanceFollowRedirects(false); c.setUseCaches(false);
    c.setConnectTimeout(20000); c.setReadTimeout(60000); c.setRequestMethod(method);
    c.setRequestProperty("Connection", "close"); // no left-over connections after we finish
    synchronized (this) { if (locked) throw new Unsafe("locked"); open.add(c); }
    return c;
  }
}
