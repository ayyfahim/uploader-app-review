package up;
import java.io.*;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.function.LongConsumer;
import org.json.*;
/** One-time: tells the endpoint this phone's number, waits for the test text to arrive, then says "it arrived". Runs on mobile data like everything else. */
public final class NumberStep implements Runner.Work {
  /** The test text looks like an upload order with this name. It never starts an upload. */
  public static final String JOB = "number-ok", SEEN = "numberSeen", OK = "numberOk";
  static final int WAIT_SECONDS = 180, TRIES = 3; // every try may cost a text
  private final Config c; private final Store s; private final String number; private final LongConsumer sleep; private boolean sent; private int tries, waited; private long n;
  public NumberStep(Config c, Store s, String number, LongConsumer sleep) { this.c = c; this.s = s; this.number = number; this.sleep = sleep; s.put(SEEN, null); }
  /** 017..., +880 17... or 88017... -> 88017... Null if it is not a Bangladeshi mobile number. */
  public static String tidy(String t) {
    t = t == null ? "" : t.replaceAll("[\\s()+.-]", ""); if (t.startsWith("00")) t = t.substring(2); if (t.startsWith("01")) t = "88" + t;
    return t.matches("8801[3-9][0-9]{8}") ? t : null;
  }
  @Override public String run(String job, SafeNet net, Runner.Progress p) throws IOException, Fatal {
    if (!sent) {
      if (++tries > TRIES) throw new Fatal("The connection is too weak right now. Please try again later.");
      p.tick("Sending a test text to this phone...", ++n); put(net, false); sent = true;
    }
    while (s.get(SEEN) == null) {
      if (waited++ >= WAIT_SECONDS) throw new Fatal("The test text did not arrive. Check the number and try again.");
      p.tick("Waiting for the test text. This takes up to 3 minutes.", ++n); sleep.accept(1000);
    }
    p.tick("The text arrived. Saving...", ++n); put(net, true); s.put(SEEN, null); s.put(OK, "1"); return "number is correct";
  }
  private void put(SafeNet net, boolean arrived) throws IOException, Fatal {
    HttpURLConnection h = net.open("PUT", c.mailbox + "/number"); h.setRequestProperty("Authorization", "Bearer " + c.mailboxKey); h.setRequestProperty("Content-Type", "application/json");
    byte[] b = ("{\"number\":\"" + number + "\",\"arrived\":" + arrived + "}").getBytes(StandardCharsets.UTF_8); h.setDoOutput(true); h.setFixedLengthStreamingMode(b.length);
    try (OutputStream o = h.getOutputStream()) { o.write(b); }
    int code = h.getResponseCode(); if (code == 200) return;
    String t = ""; try (InputStream e = h.getErrorStream()) { if (e != null) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] d = new byte[1024]; int k; while ((k = e.read(d)) > 0 && o.size() < 100000) o.write(d, 0, k); t = o.toString("UTF-8"); } } // readAllBytes needs Android 13
    if (code >= 500 && arrived) throw new IOException("busy"); // saying it again costs nothing
    try { t = new JSONObject(t).getString("error"); } catch (JSONException e) { t = "Error " + code; } throw new Fatal(t);
  }
}
