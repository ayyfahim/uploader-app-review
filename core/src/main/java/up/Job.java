package up;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
/** One upload order from the cloud. Checks it against YouTube's rules and turns it into YouTube's format. */
public final class Job {
  static final Set<String> KNOWN = new HashSet<>(Arrays.asList("video", "size", "sha256", "title", "description", "tags", "category",
      "visibility", "publishAt", "madeForKids", "aiContent", "paidPromotion", "notifySubscribers", "embeddable", "showLikes", "license",
      "language", "audioLanguage", "recordingDate", "thumbnail", "playlist"));
  public final JSONObject j;
  public Job(String text) throws Fatal {
    try { j = new JSONObject(text); } catch (JSONException e) { throw new Fatal("job file is broken"); }
    for (java.util.Iterator<String> i = j.keys(); i.hasNext(); ) { String k = i.next(); if (!KNOWN.contains(k)) throw new Fatal("unknown option: " + k); }
    name(need("video")); if (j.has("thumbnail")) name(j.optString("thumbnail"));
    if (j.optLong("size") <= 0) throw new Fatal("size missing");
    if (!need("sha256").matches("[0-9a-f]{64}")) throw new Fatal("sha256 missing");
    text("title", need("title"), 100); text("description", j.optString("description"), 5000);
    String v = need("visibility");
    if (!Arrays.asList("public", "unlisted", "private", "schedule").contains(v)) throw new Fatal("visibility must be public, unlisted, private or schedule");
    if (v.equals("schedule") != j.has("publishAt")) throw new Fatal("publishAt goes with visibility=schedule, and only then");
    if (v.equals("schedule")) try { Instant.parse(j.optString("publishAt")); } catch (DateTimeParseException e) { throw new Fatal("publishAt must look like 2027-01-31T18:00:00Z"); }
    // No silent guesses on the legal ones: the order must say yes or no.
    for (String k : new String[] {"madeForKids", "aiContent"}) if (!(j.opt(k) instanceof Boolean)) throw new Fatal(k + " must be true or false");
    for (String k : new String[] {"paidPromotion", "notifySubscribers", "embeddable", "showLikes"}) if (j.has(k) && !(j.opt(k) instanceof Boolean)) throw new Fatal(k + " must be true or false");
    if (j.has("license") && !j.optString("license").matches("youtube|creativeCommon")) throw new Fatal("license must be youtube or creativeCommon");
    int n = 0; JSONArray t = tags();
    for (int i = 0; i < t.length(); i++) { String s = t.optString(i); text("tag", s, 100); n += s.length() + (s.contains(" ") ? 2 : 0) + (i > 0 ? 1 : 0); }
    if (n > 500) throw new Fatal("tags are too long together (max 500)");
  }
  private String need(String k) throws Fatal { String s = j.optString(k).trim(); if (s.isEmpty()) throw new Fatal(k + " missing"); return s; }
  private static void name(String s) throws Fatal { if (!s.matches("[A-Za-z0-9_][A-Za-z0-9._-]{0,99}")) throw new Fatal("bad file name"); }
  private static void text(String what, String s, int max) throws Fatal {
    if (s.codePointCount(0, s.length()) > max) throw new Fatal(what + " is too long (max " + max + ")");
    if (s.contains("<") || s.contains(">")) throw new Fatal(what + " can't contain < or >");
  }
  JSONArray tags() throws Fatal { if (!j.has("tags")) return new JSONArray(); JSONArray a = j.optJSONArray("tags"); if (a == null) throw new Fatal("tags must be a list"); return a; }
  /** YouTube publishes at once if the time is already past, so a late job must be stopped here. */
  public void checkTime(long nowMs) throws Fatal {
    if (j.has("publishAt") && Instant.parse(j.optString("publishAt")).toEpochMilli() < nowMs + 15 * 60000L) throw new Fatal("too late for the scheduled time");
  }
  public String parts() { return "snippet,status,paidProductPlacementDetails" + (j.has("recordingDate") ? ",recordingDetails" : ""); }
  public JSONObject youtube() {
    try {
      JSONObject sn = new JSONObject().put("title", j.getString("title")).put("description", j.optString("description"))
          .put("tags", j.has("tags") ? j.getJSONArray("tags") : new JSONArray()).put("categoryId", j.optString("category", "22"));
      if (j.has("language")) sn.put("defaultLanguage", j.getString("language"));
      if (j.has("audioLanguage")) sn.put("defaultAudioLanguage", j.getString("audioLanguage"));
      boolean sch = j.has("publishAt");
      JSONObject st = new JSONObject().put("privacyStatus", sch ? "private" : j.getString("visibility"))
          .put("selfDeclaredMadeForKids", j.getBoolean("madeForKids")).put("containsSyntheticMedia", j.getBoolean("aiContent"))
          .put("license", j.optString("license", "youtube")).put("embeddable", j.optBoolean("embeddable", true)).put("publicStatsViewable", j.optBoolean("showLikes", true));
      if (sch) st.put("publishAt", j.getString("publishAt"));
      JSONObject o = new JSONObject().put("snippet", sn).put("status", st)
          .put("paidProductPlacementDetails", new JSONObject().put("hasPaidProductPlacement", j.optBoolean("paidPromotion", false)));
      if (j.has("recordingDate")) o.put("recordingDetails", new JSONObject().put("recordingDate", j.getString("recordingDate")));
      return o;
    } catch (JSONException e) { throw new IllegalStateException(e); }
  }
}
