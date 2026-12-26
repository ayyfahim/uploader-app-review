package up;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.function.*;
import org.json.*;
/** One-time YouTube sign-in with a code (Google's "TV" way). Runs on mobile data like everything else. */
public final class Login implements Runner.Work {
  private final Config c; private final Store s; private final LongConsumer sleep; private final BooleanSupplier closed;
  private String device, show, access; private int every = 5; private long n;
  public Login(Config c, Store s, LongConsumer sleep, BooleanSupplier closed) { this.c = c; this.s = s; this.sleep = sleep; this.closed = closed; }
  @Override public String run(String job, SafeNet net, Runner.Progress p) throws IOException, Fatal {
    try {
      if (access == null) {
        if (device == null) {
          p.tick("Asking Google for a code...", 0);
          Reply r = post(net, c.deviceUrl, "client_id=" + enc(c.clientId) + "&scope=" + enc("https://www.googleapis.com/auth/youtube"));
          if (r.code != 200) throw r.problem("Google sign-in");
          device = r.j.getString("device_code"); every = r.j.optInt("interval", 5);
          show = "Go to:  " + r.j.getString("verification_url") + "\nType this code:  " + r.j.getString("user_code");
          s.put("hold", "1"); // from now on a sign-in page may be open
        }
        while (access == null) {
          p.tick(show, ++n);
          for (int i = 0; i < every; i++) { if (closed.getAsBoolean()) { s.put("hold", null); throw new Fatal("Sign-in cancelled"); } sleep.accept(1000); }
          Reply r = post(net, c.tokenUrl, "client_id=" + enc(c.clientId) + "&client_secret=" + enc(c.clientSecret) + "&device_code=" + enc(device) + "&grant_type=" + enc("urn:ietf:params:oauth:grant-type:device_code"));
          if (r.code == 200) { access = r.j.getString("access_token"); s.put("refreshToken", r.j.getString("refresh_token")); break; }
          String e = r.j.optString("error");
          if (e.equals("slow_down")) every += 5;
          else if (e.equals("expired_token") || e.equals("invalid_grant")) device = null;
          else if (e.equals("access_denied")) { show = "You pressed No on Google's page."; device = null; }
          else if (!e.equals("authorization_pending")) throw r.problem("Google sign-in");
          if (device == null) throw new IOException("needs a new code");
        }
      }
      if (s.get("channel") == null) {
        HttpURLConnection h = net.open("GET", c.youtube + "/youtube/v3/channels?part=snippet&mine=true"); h.setRequestProperty("Authorization", "Bearer " + access);
        Reply r = new Reply(h); JSONArray a = r.j.optJSONArray("items");
        if (r.code != 200) throw r.problem("YouTube");
        s.put("channel", a == null || a.length() == 0 ? "(this account has no channel!)" : a.getJSONObject(0).getJSONObject("snippet").getString("title"));
      }
      while (!closed.getAsBoolean()) { p.tick("Connected to: " + s.get("channel") + "\n\nNow sign out and close the Google page, then tap the button.", ++n); sleep.accept(1000); }
      s.put("hold", null); return "connected";
    } catch (JSONException e) { throw new IOException("strange answer from Google"); }
  }
  private static String enc(String v) throws IOException { return URLEncoder.encode(v, "UTF-8"); }
  private static Reply post(SafeNet net, String url, String body) throws IOException {
    HttpURLConnection h = net.open("POST", url); byte[] b = body.getBytes("UTF-8");
    h.setRequestProperty("Content-Type", "application/x-www-form-urlencoded"); h.setDoOutput(true); h.setFixedLengthStreamingMode(b.length);
    try (OutputStream o = h.getOutputStream()) { o.write(b); } return new Reply(h);
  }
  private static final class Reply {
    final int code; final JSONObject j; final String text;
    Reply(HttpURLConnection h) throws IOException {
      code = h.getResponseCode(); InputStream i = code < 400 ? h.getInputStream() : h.getErrorStream(); ByteArrayOutputStream o = new ByteArrayOutputStream();
      if (i != null) try (InputStream in = i) { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }
      text = o.toString("UTF-8"); JSONObject t; try { t = new JSONObject(text); } catch (JSONException e) { t = new JSONObject(); } j = t;
    }
    IOException problem(String what) throws Fatal { if (code >= 500 || code == 429 || code == 408) return new IOException(what + " busy"); throw new Fatal(what + " refused (" + code + ") " + text.replaceAll("\\s+", " ").substring(0, Math.min(200, text.replaceAll("\\s+", " ").length()))); }
  }
}
