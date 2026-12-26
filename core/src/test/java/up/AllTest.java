package up;
import static org.junit.Assert.*;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;
import org.junit.*;
public class AllTest extends ChaosBase {
  @Test(timeout = 20000) public void normalTrip() throws Exception {
    uploads(); backToNormal();
    assertArrayEquals(v, c.videos.get("vid0")); assertEquals("public", c.meta.get("vid0").getJSONObject("status").getString("privacyStatus"));
    assertTrue(new JSONObject(new String(c.mail.get("j/result.json"))).getBoolean("ok"));
    int firstNet = p.ev.indexOf("net"), lastNet = p.ev.lastIndexOf("net");
    assertTrue(p.ev.indexOf("wifi false") < firstNet && p.ev.indexOf("mobile true") < firstNet);
    assertTrue(lastNet < p.ev.lastIndexOf("mobile false") && p.ev.lastIndexOf("mobile false") < p.ev.lastIndexOf("wifi true"));
    assertTrue(p.screens.get(0).contains("don't touch")); assertEquals(0, dir.list().length);
  }
  @Test(timeout = 20000) public void schedule() throws Exception {
    order("\"visibility\":\"schedule\",\"publishAt\":\"2035-01-01T10:00:00Z\""); uploads();
    JSONObject st = c.meta.get("vid0").getJSONObject("status"); assertEquals("private", st.getString("privacyStatus")); assertEquals("2035-01-01T10:00:00Z", st.getString("publishAt"));
  }
  @Test(timeout = 20000) public void lateScheduleIsNotPublishedByAccident() { order("\"visibility\":\"schedule\",\"publishAt\":\"2020-01-01T10:00:00Z\""); assertEquals(Runner.End.FAILED, r.go("j")); assertTrue(c.videos.isEmpty()); backToNormal(); }
  @Test(timeout = 20000) public void noDataGivesUpAfter5Minutes() { p.signal = false; assertEquals(Runner.End.NO_DATA, r.go("j")); assertTrue(p.t >= 300000 && p.t < 330000); assertEquals(0, p.requests); assertTrue(c.log.isEmpty()); backToNormal(); }
  @Test(timeout = 20000) public void barsButNoInternet() { p.netWorks = false; assertEquals(Runner.End.NO_DATA, r.go("j")); assertEquals(0, p.requests); backToNormal(); }
  @Test(timeout = 20000) public void dataRunsOutHalfWay() { p.onState = q -> { if (c.log.size() > 7) q.signal = false; }; assertEquals(Runner.End.NO_DATA, r.go("j")); assertTrue(c.videos.isEmpty()); backToNormal();
    p.onState = q -> {}; p.signal = true; fresh(); uploads(); assertEquals(1, c.videos.size()); assertEquals(1, c.sess.size()); assertArrayEquals(v, c.videos.get("vid0")); backToNormal(); }
  @Test(timeout = 20000) public void serverAlwaysBusyStillGivesUp() { c.chaos = new Random(1); c.chaosPct = 100; assertEquals(Runner.End.NO_DATA, r.go("j")); assertTrue(p.t < 400000); backToNormal(); }
  @Test(timeout = 20000) public void dataComesBackWithin5Minutes() { p.signal = false; p.onSleep = q -> { if (q.t > 240000) q.signal = true; }; uploads(); backToNormal(); }
  @Test(timeout = 20000) public void wifiWontTurnOff() { p.stuckWifi = true; assertEquals(Runner.End.NO_DATA, r.go("j")); assertEquals(0, p.requests); assertTrue(c.log.isEmpty()); backToNormal(); }
  @Test(timeout = 20000) public void wifiComesOnHalfWay() { int[] n = {0}; p.onState = q -> { if (n[0]++ == 60) q.wifi = true; }; uploads(); assertTrue(n[0] > 60); assertArrayEquals(v, c.videos.get("vid0")); backToNormal(); }
  @Test(timeout = 20000) public void vpnIsRefused() { p.vpn = true; assertEquals(Runner.End.NO_DATA, r.go("j")); assertEquals(0, p.requests); }
  @Test(timeout = 20000) public void noHelperChangesNothing() { p.helper = false; assertEquals(Runner.End.NO_HELPER, r.go("j")); assertTrue(p.ev.isEmpty()); assertTrue(p.wifi); assertEquals(0, p.requests); }
  @Test(timeout = 20000) public void helperDiesHalfWay() { // can't switch back by itself: must say so, stay leak-free, and fix it next time
    p.onState = q -> { if (c.log.size() == 5) q.dead = true; }; r.go("j"); assertTrue(r.message, r.message.contains("by hand")); assertFalse("Wi-Fi stays off = safe side", p.wifi); assertEquals(0, p.leaks); assertNotNull(s.get("before"));
    p.onState = q -> {}; p.dead = false; fresh(); r.restore(); backToNormal(); }
  @Test(timeout = 20000) public void lostFinalAnswerDoesNotUploadTwice() { c.loseFinalAnswer = true; uploads(); assertEquals(1, c.videos.size()); }
  @Test(timeout = 20000) public void sameJobTwiceUploadsOnce() { r.go("j"); fresh(); uploads(); assertEquals(1, c.videos.size()); }
  @Test(timeout = 20000) public void expiredLinkStartsOver() { c.expireSession = true; uploads(); assertEquals(1, c.videos.size()); }
  @Test(timeout = 20000) public void signInRunsOutHalfWay() { p.onState = q -> { if (c.log.size() == 6) c.expireToken(); }; uploads(); assertEquals(1, c.videos.size()); }
  @Test(timeout = 20000) public void youtubeRefuses() { c.refuse = true; assertEquals(Runner.End.FAILED, r.go("j")); assertTrue(r.message, r.message.contains("uploadLimitExceeded")); assertTrue(new String(c.mail.get("j/result.json")).contains("uploadLimitExceeded")); backToNormal(); }
  @Test(timeout = 20000) public void warnsIfYouTubeChangedVisibility() { c.sayPrivate = true; r.go("j"); assertTrue(new String(c.mail.get("j/result.json")).contains("different visibility")); }
  @Test(timeout = 20000) public void damagedVideoIsNotUploaded() { byte[] bad = v.clone(); bad[5]++; c.mail.put("j/v.mp4", bad); assertEquals(Runner.End.FAILED, r.go("j")); assertTrue(c.videos.isEmpty()); }
  @Test(timeout = 20000) public void stopButton() { p.onState = q -> { if (c.log.size() == 6) r.stop(); }; assertEquals(Runner.End.STOPPED, r.go("j")); assertTrue(c.videos.isEmpty()); backToNormal(); }
  @Test(timeout = 20000) public void crashThenTidyUp() { // app dies mid-way: switches were changed, memory says how it was
    s.put("before", "100"); p.wifi = false; p.mobile = true; p.quiet = true; r.restore(); backToNormal(); }
  @Test(timeout = 20000) public void afterSuccessAlwaysWifiOnMobileOff() { p.wifi = false; p.mobile = true; uploads(); backToNormal(); }
  @Test(timeout = 20000) public void afterGivingUpItIsAsBefore() { p.wifi = false; p.mobile = true; p.signal = false; assertEquals(Runner.End.NO_DATA, r.go("j")); assertFalse(p.wifi); assertTrue(p.mobile); }
  Login login; boolean closed;
  void loginRunner() { login = new Login(cfg, s, p::sleep, () -> closed); net = new SafeNet(p, true); net.everyMs = 0; r = new Runner(p, s, net, login); }
  @Test(timeout = 20000) public void signIn() { cfg.refreshToken = null; loginRunner(); p.onSleep = q -> { if (q.t > 20000) c.approve = true; if (s.get("refreshToken") != null && q.t > 60000) closed = true; if (!closed) assertFalse("Wi-Fi on while the page is open", q.wifi && s.get("hold") != null); };
    assertEquals(r.message, Runner.End.DONE, r.go("login")); assertEquals("rt", s.get("refreshToken")); assertEquals("My Channel", s.get("channel")); assertTrue(p.screens.toString().contains("ABCD-EFGH")); backToNormal(); }
  @Test(timeout = 20000) public void signInCancelled() { loginRunner(); p.onSleep = q -> { if (q.t > 20000) closed = true; }; assertEquals(Runner.End.FAILED, r.go("login")); assertNull(s.get("refreshToken")); backToNormal(); }
  @Test(timeout = 20000) public void signInSignalLostKeepsWifiOff() { loginRunner(); p.onSleep = q -> { if (q.t > 20000) q.signal = false; }; r.go("login"); assertFalse(p.wifi); assertNotNull(s.get("before")); s.put("hold", null); r.restore(); backToNormal(); }
  void numberRunner() { NumberStep w = new NumberStep(cfg, s, "8801712345678", p::sleep); net = new SafeNet(p, true); net.everyMs = 0; r = new Runner(p, s, net, w); }
  long numberPuts() { return c.log.stream().filter(x -> x.equals("PUT /mail/number")).count(); }
  @Test(timeout = 20000) public void numberArrives() { numberRunner(); p.onSleep = q -> { if (q.t > 40000) s.put(NumberStep.SEEN, "1"); }; assertEquals(r.message, Runner.End.DONE, r.go("number")); assertEquals("1", s.get(NumberStep.OK)); assertTrue(new String(c.mail.get("number")).contains("\"arrived\":true")); assertEquals(2, numberPuts()); backToNormal(); }
  @Test(timeout = 20000) public void wrongNumberIsNotSaved() { numberRunner(); assertEquals(Runner.End.FAILED, r.go("number")); assertTrue(r.message.contains("did not arrive")); assertNull(s.get(NumberStep.OK)); assertEquals(1, numberPuts()); backToNormal(); }
  @Test(timeout = 20000) public void numberNeverUsesWifi() { p.stuckWifi = true; numberRunner(); assertEquals(Runner.End.NO_DATA, r.go("number")); assertEquals(0, p.requests); backToNormal(); }
  @Test(timeout = 20000) public void numberWeakSignalDoesNotSpamTexts() { c.chaos = new Random(1) { public boolean nextBoolean() { return false; } }; c.chaosPct = 100; numberRunner(); assertEquals(Runner.End.FAILED, r.go("number")); assertTrue(numberPuts() <= 2 * NumberStep.TRIES); backToNormal(); }
  @Test(timeout = 20000) public void numberSpelling() { for (String x : new String[] {"01712345678", "+880 1712-345678", "8801712345678", "008801712345678"}) assertEquals("8801712345678", NumberStep.tidy(x)); for (String x : new String[] {null, "", "0171234567", "01212345678", "017123456789", "4512345678"}) assertNull(NumberStep.tidy(x)); }
  @Test(timeout = 20000) public void doorIsLockedByDefaultAndNeedsHttps() throws Exception {
    p.wifi = false; p.mobile = p.held = true; SafeNet n = new SafeNet(p, false);
    try { n.open("GET", "https://x.test/"); fail(); } catch (SafeNet.Unsafe e) { assertTrue(e.getMessage().contains("locked")); }
    n.unlock(); try { n.open("GET", "http://x.test/"); fail(); } catch (SafeNet.Unsafe e) { assertTrue(e.getMessage().contains("https")); }
    p.wifi = true; try { n.open("GET", "https://x.test/"); fail(); } catch (SafeNet.Unsafe e) { assertTrue(e.getMessage().contains("Wi-Fi")); }
    p.wifi = false; try { n.open("GET", "https://x.test/"); fail(); } catch (SafeNet.Unsafe e) { assertTrue("must stay locked after an alarm", e.getMessage().contains("locked")); }
    assertEquals(0, p.requests);
  }
  @Test(timeout = 20000) public void gateEveryCombination() { int ok = 0; for (int i = 0; i < 32; i++) { Gate.State g = new Gate.State(); g.wifiSwitchOn = (i & 1) != 0; g.otherInternet = (i & 2) != 0; g.vpn = (i & 4) != 0; g.cellPresent = (i & 8) != 0; g.cellWorks = (i & 16) != 0; if (Gate.why(g) == null) { ok++; assertEquals(24, i); } } assertEquals(1, ok); assertNotNull(Gate.why(null)); }
  @Test(timeout = 20000) public void triggerRules() {
    String m = Trigger.make(KEY, "job-1", 1000); assertTrue(m.length() < 160);
    assertEquals("job-1", Trigger.accept(m, KEY, 1005, s)); assertNull("used twice", Trigger.accept(m, KEY, 1006, s));
    assertNull(Trigger.accept(Trigger.make("x" + KEY, "job-1", 1000), KEY, 1000, s)); assertNull("too old", Trigger.accept(Trigger.make(KEY, "a", 1000), KEY, 1000 + 1441, s));
    assertNull(Trigger.accept(Trigger.make(KEY, "a", 2000), KEY, 1000, s)); assertNull(Trigger.accept(m.replace("job-1", "job-2"), KEY, 1000, s));
    for (String x : new String[] {null, "", "hi", "ytjob", "ytjob ../x 1 1", "Your code is 123456"}) assertNull(Trigger.accept(x, KEY, 1000, s));
  }
  @Test(timeout = 20000) public void badOrders() {
    String ok = new String(FakeCloud.order(v, "\"visibility\":\"public\"")); String[][] bad = {
      {"\"visibility\":\"public\"", "\"visibility\":\"Public\""}, {",\"visibility\":\"public\"", ""}, {"\"title\":\"Test\"", "\"title\":\"<b>\""}, {"\"title\":\"Test\"", "\"title\":\"" + "x".repeat(101) + "\""},
      {"\"madeForKids\":false,", ""}, {"\"aiContent\":true,", ""}, {"v.mp4", "../v.mp4"}, {"\"visibility\":\"public\"", "\"visibility\":\"schedule\""}, {"\"visibility\":\"public\"", "\"visibility\":\"public\",\"publishAt\":\"2035-01-01T10:00:00Z\""},
      {"\"visibility\":\"public\"", "\"visibility\":\"schedule\",\"publishAt\":\"tomorrow\""}, {"\"visibility\":\"public\"", "\"visibility\":\"public\",\"tilte\":1"}, {"\"visibility\":\"public\"", "\"visibility\":\"public\",\"tags\":[\"" + "y".repeat(99) + "\",\"" + "y".repeat(99) + "\",\"" + "y".repeat(99) + "\",\"" + "y".repeat(99) + "\",\"" + "y".repeat(99) + "\",\"yyy\"]"}};
    try { new Job(ok); } catch (Fatal f) { fail(f.getMessage()); }
    for (String[] b : bad) { String t = ok.replace(b[0], b[1]); assertNotEquals(ok, t); try { new Job(t); fail("accepted: " + b[1]); } catch (Fatal expected) { } }
  }
}
