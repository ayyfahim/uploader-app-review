package up;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
/** Pretend mailbox + pretend Google sign-in + pretend YouTube. Can be told to misbehave. */
public class FakeCloud {
  public final Map<String, byte[]> mail = new ConcurrentHashMap<>();
  public final List<String> log = Collections.synchronizedList(new ArrayList<>());
  public final Map<String, byte[]> videos = new ConcurrentHashMap<>();       // finished uploads
  public final Map<String, JSONObject> meta = new ConcurrentHashMap<>();
  static class Sess { ByteArrayOutputStream got = new ByteArrayOutputStream(); JSONObject meta; long size; String done; }
  final Map<String, Sess> sess = new ConcurrentHashMap<>();
  public volatile Random chaos; public volatile int chaosPct = 0;              // random failures
  public volatile boolean loseFinalAnswer, expireSession, refuse, sayPrivate, approve; public volatile int delayMs; volatile String goodToken = "t1"; int tok = 1;
  public final HttpServer srv;
  public FakeCloud(int port) throws IOException {
    srv = HttpServer.create(new InetSocketAddress(port), 0); srv.setExecutor(Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
    srv.createContext("/", x -> { try { handle(x); } catch (Throwable e) { log.add("ERR " + e); } finally { x.close(); } }); srv.start();
  }
  public int port() { return srv.getAddress().getPort(); }
  boolean boom() { return chaos != null && chaos.nextInt(100) < chaosPct; }
  static void say(HttpExchange x, int c, String b) throws IOException { byte[] d = b.getBytes(StandardCharsets.UTF_8); x.sendResponseHeaders(c, d.length == 0 ? -1 : d.length); if (d.length > 0) x.getResponseBody().write(d); }
  public void expireToken() { goodToken = "none"; }
  void handle(HttpExchange x) throws Exception {
    String m = x.getRequestMethod(), p = x.getRequestURI().getPath(); log.add(m + " " + p);
    if (delayMs > 0) Thread.sleep(delayMs);
    if (boom()) { if (chaos.nextBoolean()) say(x, 503, "busy"); return; }       // busy, or just hang up
    if (p.startsWith("/mail/")) {
      if (!"Bearer mk".equals(x.getRequestHeaders().getFirst("Authorization"))) { say(x, 403, "no"); return; }
      String k = p.substring(6);
      if (m.equals("PUT")) { mail.put(k, x.getRequestBody().readAllBytes()); say(x, 200, "ok"); return; }
      byte[] d = mail.get(k); if (d == null) { say(x, 404, "none"); return; }
      String r = x.getRequestHeaders().getFirst("Range"); int from = r == null ? 0 : Integer.parseInt(r.replaceAll("bytes=(\\d+)-", "$1"));
      x.sendResponseHeaders(r == null ? 200 : 206, d.length - from);
      int end = boom() ? from + (d.length - from) / 2 : d.length; x.getResponseBody().write(d, from, end - from); return;
    }
    if (p.equals("/device/code")) { x.getRequestBody().readAllBytes(); say(x, 200, "{\"device_code\":\"dc\",\"user_code\":\"ABCD-EFGH\",\"verification_url\":\"https://www.google.com/device\",\"expires_in\":1800,\"interval\":5}"); return; }
    if (p.equals("/token")) { String b = new String(x.getRequestBody().readAllBytes());
      if (b.contains("device_code=dc")) { if (!approve) { say(x, 428, "{\"error\":\"authorization_pending\"}"); return; } goodToken = "t" + (++tok); say(x, 200, "{\"access_token\":\"" + goodToken + "\",\"refresh_token\":\"rt\"}"); return; } if (!b.contains("refresh_token=rt")) { say(x, 400, "invalid_grant"); return; } goodToken = "t" + (++tok); say(x, 200, "{\"access_token\":\"" + goodToken + "\"}"); return; }
    if (!("Bearer " + goodToken).equals(x.getRequestHeaders().getFirst("Authorization"))) { x.getRequestBody().readAllBytes(); say(x, 401, "expired"); return; }
    if (p.equals("/youtube/v3/channels")) { say(x, 200, "{\"items\":[{\"snippet\":{\"title\":\"My Channel\"}}]}"); return; }
    if (p.equals("/upload/youtube/v3/videos")) {
      String b = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      if (refuse) { say(x, 400, "uploadLimitExceeded"); return; }
      Sess s = new Sess(); s.meta = new JSONObject(b); s.size = Long.parseLong(x.getRequestHeaders().getFirst("X-Upload-Content-Length"));
      String id = "s" + sess.size(); sess.put(id, s); x.getResponseHeaders().add("Location", "http://" + x.getRequestHeaders().getFirst("Host") + "/session/" + id); say(x, 200, ""); return;
    }
    if (p.startsWith("/session/")) {
      if (expireSession) { expireSession = false; x.getRequestBody().readAllBytes(); say(x, 404, "gone"); return; }
      Sess s = sess.get(p.substring(9)); if (s == null) { say(x, 404, ""); return; }
      synchronized (s) {
        String r = x.getRequestHeaders().getFirst("Content-Range");
        if (!r.startsWith("bytes */")) {
          long a = Long.parseLong(r.substring(6, r.indexOf('-'))), z = Long.parseLong(r.substring(r.indexOf('-') + 1, r.indexOf('/')));
          if (a != s.got.size()) { say(x, 400, "wrong place " + a + " have " + s.got.size()); return; }
          if (z + 1 != s.size && (z + 1 - a) % 262144 != 0) { say(x, 400, "bad chunk"); return; }
          byte[] b = new byte[65536]; int n; long cut = boom() ? (z - a) / 2 / 262144 * 262144 : Long.MAX_VALUE, t = 0;
          while ((n = x.getRequestBody().read(b)) > 0) { int k = (int) Math.min(n, cut - t); if (k <= 0) return; s.got.write(b, 0, k); t += k; }
        }
        if (s.got.size() == s.size) {
          if (s.done == null) { s.done = "vid" + videos.size(); videos.put(s.done, s.got.toByteArray()); meta.put(s.done, s.meta); }
          if (loseFinalAnswer) { loseFinalAnswer = false; return; }
          JSONObject st = new JSONObject(s.meta.getJSONObject("status").toString()); if (sayPrivate) st.put("privacyStatus", "private");
          say(x, 200, new JSONObject().put("id", s.done).put("status", st).toString());
        } else { if (s.got.size() > 0) x.getResponseHeaders().add("Range", "bytes=0-" + (s.got.size() - 1)); say(x, 308, ""); }
      } return;
    }
    x.getRequestBody().readAllBytes(); say(x, 200, "{}");
  }
  public static byte[] order(byte[] video, String extra) { return ("{\"video\":\"v.mp4\",\"size\":" + video.length + ",\"sha256\":\"" + sha(video) + "\",\"title\":\"Test\",\"madeForKids\":false,\"aiContent\":true," + extra + "}").getBytes(StandardCharsets.UTF_8); }
  static String sha(byte[] b) { try { StringBuilder o = new StringBuilder(); for (byte x : java.security.MessageDigest.getInstance("SHA-256").digest(b)) o.append(String.format("%02x", x)); return o.toString(); } catch (Exception e) { throw new RuntimeException(e); } }
  public static byte[] video(int n) { byte[] b = new byte[n]; new Random(7).nextBytes(b); return b; }
  /** For the Android test: args = port, folder for log + stored results, delay */
  public static void main(String[] a) throws Exception {
    FakeCloud c = new FakeCloud(Integer.parseInt(a[0])); c.delayMs = Integer.parseInt(a[2]); new Timer(true).schedule(new TimerTask() { public void run() { c.approve = Files.exists(Path.of("/tmp/upl/approve")); } }, 0, 500); byte[] v = video(2_500_000);
    for (String id : new String[] {"n1", "n2", "n3", "n4", "n5", "n6", "n7", "n8", "n9"}) { c.mail.put(id + "/job.json", order(v, "\"visibility\":\"schedule\",\"publishAt\":\"2035-01-01T10:00:00Z\"")); c.mail.put(id + "/v.mp4", v); }
    byte[] big = video(60_000_000); // n4 is for "hold to stop": it must still be uploading when the finger has been down for 5 seconds
    c.mail.put("n4/job.json", order(big, "\"visibility\":\"private\"")); c.mail.put("n4/v.mp4", big);
    while (true) { Thread.sleep(500); StringBuilder o = new StringBuilder(); synchronized (c.log) { for (String s : c.log) o.append(s).append('\n'); }
      for (String k : c.videos.keySet()) o.append("VIDEO ").append(k).append(Arrays.equals(c.videos.get(k), v) ? " EXACT " : " DAMAGED ").append(c.meta.get(k)).append('\n');
      for (String k : c.mail.keySet()) if (k.endsWith("result.json")) o.append("RESULT ").append(k).append(' ').append(new String(c.mail.get(k))).append('\n');
      Files.writeString(Path.of(a[1]), o.toString()); }
  }
}
