package up;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
/** Checks the "go" text message. Works fully offline. Format: "ytjob <jobId> <minute> <seal>" */
public final class Trigger {
  static final long MAX_AGE_MIN = 24 * 60;
  public static String seal(String key, String body) {
    try {
      Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      StringBuilder b = new StringBuilder();
      byte[] d = m.doFinal(body.getBytes(StandardCharsets.UTF_8));
      for (int i = 0; i < 16; i++) b.append(String.format("%02x", d[i]));
      return b.toString();
    } catch (Exception e) { throw new IllegalStateException(e); }
  }
  public static String make(String key, String job, long minute) { String b = "ytjob " + job + " " + minute; return b + " " + seal(key, b); }
  /** Returns the job id, or null if this is not a valid, fresh, never-used "go" message. */
  public static String accept(String sms, String key, long nowMinute, Store s) {
    if (sms == null || key == null || key.length() < 32) return null;
    String[] p = sms.trim().split(" ");
    if (p.length != 4 || !p[0].equals("ytjob") || !p[1].matches("[a-z0-9-]{1,40}") || !p[2].matches("\\d{1,12}")) return null;
    if (!MessageDigest.isEqual(seal(key, p[0] + " " + p[1] + " " + p[2]).getBytes(), p[3].getBytes())) return null;
    long age = nowMinute - Long.parseLong(p[2]);
    if (age > MAX_AGE_MIN || age < -10) return null;
    String used = s.get("used"); if (used == null) used = "";
    if (used.contains(p[3])) return null;
    // seals older than a day are refused by age anyway, so keeping the newest 200 is plenty
    String[] old = used.trim().isEmpty() ? new String[0] : used.trim().split(" ");
    StringBuilder keep = new StringBuilder();
    for (int i = Math.max(0, old.length - 199); i < old.length; i++) keep.append(old[i]).append(' ');
    s.put("used", keep + p[3]);
    return p[1];
  }
}
