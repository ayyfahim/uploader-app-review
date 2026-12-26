package up;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.JSONException;
import org.json.JSONObject;
/** Fetch order -> fetch video -> send to YouTube -> report. Can be called again after any break and carries on. */
public class Uploader implements Runner.Work {
  private final Config c; private final Store s; private final File dir; private final java.util.function.LongSupplier wallClock;
  private String token;
  public Uploader(Config c, Store s, File dir, java.util.function.LongSupplier wallClock) { this.c = c; this.s = s; this.dir = dir; this.wallClock = wallClock; }

  @Override public String run(String id, SafeNet net, Runner.Progress p) throws IOException, Fatal {
    String done = s.get("done." + id);
    if (done == null) {
      try { done = send(id, net, p); }
      catch (Fatal f) { try { report(id, net, new JSONObject().put("ok", false).put("error", f.getMessage())); } catch (IOException | JSONException ignored) { } throw f; }
      s.put("done." + id, done);
    }
    try { report(id, net, new JSONObject(done)); } catch (JSONException e) { throw new Fatal("bad result"); }
    clean(id);
    return done;
  }
  public void clean(String id) { new File(dir, id + ".video").delete(); s.put("session." + id, null); s.put("sentAll." + id, null); }

  private String send(String id, SafeNet net, Runner.Progress p) throws IOException, Fatal {
    p.tick("Getting the video details", 0);
    Job job = new Job(new String(small(mail("GET", id + "/job.json", net), "job file"), StandardCharsets.UTF_8));
    long size = job.j.optLong("size");
    String session = s.get("session." + id);
    if (session == null) job.checkTime(wallClock.getAsLong());
    File f = new File(dir, id + ".video");
    download(id, job, f, size, net, p);
    if (token == null) token = login(net);
    if (session == null) { job.checkTime(wallClock.getAsLong()); session = start(job, size, net); s.put("session." + id, session); }
    JSONObject v = push(id, session, f, size, net, p);
    try {
      String vid = v.getString("id"); StringBuilder warn = new StringBuilder();
      JSONObject want = job.youtube().getJSONObject("status"), got = v.optJSONObject("status");
      if (got == null || !want.getString("privacyStatus").equals(got.optString("privacyStatus"))) warn.append("YouTube set a different visibility: ").append(got == null ? "?" : got.optString("privacyStatus")).append(". ");
      if (want.has("publishAt") && (got == null || !sameTime(want.getString("publishAt"), got.optString("publishAt")))) warn.append("YouTube did not keep the schedule time. ");
      // Extras never undo a finished upload; a problem becomes a warning.
      if (job.j.has("thumbnail")) try { thumb(id, vid, job.j.getString("thumbnail"), net); } catch (IOException | Fatal e) { warn.append("thumbnail failed: ").append(e.getMessage()).append(". "); }
      if (job.j.has("playlist")) try { playlist(vid, job.j.getString("playlist"), net); } catch (IOException | Fatal e) { warn.append("playlist failed: ").append(e.getMessage()).append(". "); }
      return new JSONObject().put("ok", true).put("videoId", vid).put("warning", warn.toString().trim()).toString();
    } catch (JSONException e) { throw new Fatal("strange answer from YouTube"); }
  }
  private static boolean sameTime(String a, String b) { try { return java.time.Instant.parse(a).equals(java.time.Instant.parse(b)); } catch (RuntimeException e) { return false; } }

  private void download(String id, Job job, File f, long size, SafeNet net, Runner.Progress p) throws IOException, Fatal {
    if (f.length() > size) f.delete();
    if (dir.getUsableSpace() < size - f.length() + (50L << 20)) throw new Fatal("not enough free space on the phone");
    if (f.length() < size) {
      HttpURLConnection h = mail("GET", id + "/" + job.j.optString("video"), net);
      long at = f.length(); if (at > 0) h.setRequestProperty("Range", "bytes=" + at + "-");
      int code = h.getResponseCode();
      if (code != 200 && code != 206) throw bad(h, code, "video download");
      try (InputStream in = h.getInputStream(); FileOutputStream out = new FileOutputStream(f, code == 206 && at > 0)) {
        if (code == 200) at = 0;
        byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) { net.checkOften(); out.write(b, 0, n); at += n; if (at > size) throw new Fatal("video is bigger than the order says"); p.tick("Getting the video " + at * 100 / size + "%", at); }
      } finally { h.disconnect(); }
      if (f.length() < size) throw new IOException("download cut off");
    }
    if (!sha(f).equals(job.j.optString("sha256"))) { f.delete(); throw new Fatal("video file is damaged"); }
  }
  static String sha(File f) throws IOException {
    try (InputStream in = new FileInputStream(f)) {
      MessageDigest d = MessageDigest.getInstance("SHA-256"); byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) d.update(b, 0, n);
      StringBuilder o = new StringBuilder(); for (byte x : d.digest()) o.append(String.format("%02x", x)); return o.toString();
    } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
  }
  private String login(SafeNet net) throws IOException, Fatal {
    HttpURLConnection h = net.open("POST", c.tokenUrl);
    h.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
    write(h, ("client_id=" + enc(c.clientId) + "&client_secret=" + enc(c.clientSecret) + "&refresh_token=" + enc(c.refreshToken) + "&grant_type=refresh_token").getBytes(StandardCharsets.UTF_8));
    try { return new JSONObject(new String(small(h, "Google sign-in"), StandardCharsets.UTF_8)).getString("access_token"); } catch (JSONException e) { throw new Fatal("strange sign-in answer"); }
  }
  private String start(Job job, long size, SafeNet net) throws IOException, Fatal {
    HttpURLConnection h = net.open("POST", c.youtube + "/upload/youtube/v3/videos?uploadType=resumable&part=" + job.parts() + "&notifySubscribers=" + job.j.optBoolean("notifySubscribers", true));
    auth(h); h.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
    h.setRequestProperty("X-Upload-Content-Length", "" + size); h.setRequestProperty("X-Upload-Content-Type", "video/*");
    write(h, job.youtube().toString().getBytes(StandardCharsets.UTF_8));
    small(h, "starting the upload");
    String loc = h.getHeaderField("Location"); if (loc == null) throw new Fatal("YouTube gave no upload address"); return loc;
  }
  private JSONObject push(String id, String session, File f, long size, SafeNet net, Runner.Progress p) throws IOException, Fatal {
    long at = -1; // -1 = ask YouTube how much it already has. This is what stops double uploads.
    while (true) {
      HttpURLConnection h = net.open("PUT", session); auth(h);
      if (at < 0) { h.setRequestProperty("Content-Range", "bytes */" + size); write(h, new byte[0]); }
      else {
        int n = (int) Math.min(c.chunk, size - at);
        h.setRequestProperty("Content-Type", "video/*"); h.setRequestProperty("Content-Range", "bytes " + at + "-" + (at + n - 1) + "/" + size);
        h.setDoOutput(true); h.setFixedLengthStreamingMode(n);
        if (at + n == size) s.put("sentAll." + id, "1");
        try (RandomAccessFile r = new RandomAccessFile(f, "r"); OutputStream o = h.getOutputStream()) {
          r.seek(at); byte[] b = new byte[65536]; int left = n;
          while (left > 0) { net.checkOften(); int k = r.read(b, 0, Math.min(b.length, left)); if (k < 0) throw new IOException("file cut"); o.write(b, 0, k); left -= k; }
        }
      }
      int code = h.getResponseCode();
      if (code == 200 || code == 201) { try { return new JSONObject(new String(all(h.getInputStream()), StandardCharsets.UTF_8)); } catch (JSONException e) { throw new IOException("half an answer"); } }
      if (code == 308) {
        String r = h.getHeaderField("Range"); h.disconnect(); long next = r == null ? 0 : Long.parseLong(r.substring(r.indexOf('-') + 1)) + 1;
        if (next > at) p.tick("Sending to YouTube " + next * 100 / size + "%", size + next);
        if (next >= size) throw new IOException("YouTube is still finishing");
        at = next; continue;
      }
      if (code == 404 || code == 410) {
        if (s.get("sentAll." + id) != null) throw new Fatal("upload link expired after everything was sent - check YouTube by hand, not sending twice");
        s.put("session." + id, null); throw new IOException("upload link expired, starting over");
      }
      if (code == 401) { token = login(net); throw new IOException("signed in again"); }
      throw bad(h, code, "upload");
    }
  }
  private void thumb(String id, String vid, String name, SafeNet net) throws IOException, Fatal {
    byte[] img = small(mail("GET", id + "/" + name, net), "thumbnail");
    HttpURLConnection h = net.open("POST", c.youtube + "/upload/youtube/v3/thumbnails/set?uploadType=media&videoId=" + enc(vid)); auth(h);
    h.setRequestProperty("Content-Type", name.endsWith(".png") ? "image/png" : "image/jpeg"); write(h, img); small(h, "thumbnail");
  }
  private void playlist(String vid, String list, SafeNet net) throws IOException, Fatal, JSONException {
    HttpURLConnection h = net.open("POST", c.youtube + "/youtube/v3/playlistItems?part=snippet"); auth(h); h.setRequestProperty("Content-Type", "application/json");
    write(h, new JSONObject().put("snippet", new JSONObject().put("playlistId", list).put("resourceId", new JSONObject().put("kind", "youtube#video").put("videoId", vid))).toString().getBytes(StandardCharsets.UTF_8));
    small(h, "playlist");
  }
  private void report(String id, SafeNet net, JSONObject r) throws IOException, Fatal { HttpURLConnection h = mail("PUT", id + "/result.json", net); write(h, r.toString().getBytes(StandardCharsets.UTF_8)); small(h, "report"); }
  private HttpURLConnection mail(String m, String path, SafeNet net) throws IOException { HttpURLConnection h = net.open(m, c.mailbox + "/" + path); h.setRequestProperty("Authorization", "Bearer " + c.mailboxKey); return h; }
  private void auth(HttpURLConnection h) { h.setRequestProperty("Authorization", "Bearer " + token); }
  private static void write(HttpURLConnection h, byte[] b) throws IOException { h.setDoOutput(true); h.setFixedLengthStreamingMode(b.length); try (OutputStream o = h.getOutputStream()) { o.write(b); } }
  private byte[] small(HttpURLConnection h, String what) throws IOException, Fatal { int code = h.getResponseCode(); if (code < 200 || code > 299) throw bad(h, code, what); byte[] b; try (InputStream i = h.getInputStream()) { b = all(i); }
    if (h.getContentLength() >= 0 && b.length != h.getContentLength()) throw new IOException(what + ": answer cut off"); return b; }
  /** 5xx, 408, 429 = try again. Anything else = stop and say why. */
  private IOException bad(HttpURLConnection h, int code, String what) throws Fatal {
    String t = ""; try { InputStream e = h.getErrorStream(); if (e != null) t = new String(all(e), StandardCharsets.UTF_8); } catch (IOException ignored) { }
    if (code == 401 && token != null) { token = null; return new IOException(what + ": sign-in ran out"); }
    if (code >= 500 || code == 408 || code == 429) return new IOException(what + ": server busy " + code);
    throw new Fatal(what + " refused (" + code + ") " + t.replaceAll("\\s+", " ").substring(0, Math.min(200, t.replaceAll("\\s+", " ").length())));
  }
  private static byte[] all(InputStream i) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = i.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 50 << 20) throw new IOException("too big"); } return o.toByteArray(); }
  private static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); } }
}
