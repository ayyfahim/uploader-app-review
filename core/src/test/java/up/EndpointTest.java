package up;
import static org.junit.Assert.*;
import java.nio.file.*;
import org.json.JSONObject;
import org.junit.*;
/** The app's real code against the real endpoint code. Started by cloud/test_endpoint.mjs with HOLD=file, else skipped. */
public class EndpointTest extends ChaosBase {
  @Test(timeout = 50000) public void wholeTrip() throws Exception {
    String f = System.getProperty("hold"); Assume.assumeNotNull(f); JSONObject h = new JSONObject(Files.readString(Path.of(f))), a = h.getJSONObject("bina");
    cfg.mailbox = h.getString("base") + "/mail"; cfg.mailboxKey = a.getString("mailboxKey"); fresh();
    String job = Trigger.accept(Files.readString(Path.of(f + ".sms")), a.getString("triggerKey"), System.currentTimeMillis() / 60000, s); assertEquals("the phone accepts the endpoint's text", "j", job);
    assertEquals(r.message, Runner.End.DONE, r.go(job)); assertEquals(1, c.videos.size()); assertEquals("হ্যালো Hello", c.meta.get("vid0").getJSONObject("snippet").getString("title")); backToNormal();
  }
}
