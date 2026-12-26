package up;
import static org.junit.Assert.*;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
public abstract class ChaosBase {
  static final String KEY = "0123456789abcdef0123456789abcdef";
  static class Mem implements Store { Map<String, String> m = new HashMap<>(); public String get(String k) { return m.get(k); } public void put(String k, String v) { if (v == null) m.remove(k); else m.put(k, v); } }
  FakeCloud c; FakePhone p = new FakePhone(); Mem s = new Mem(); File dir; byte[] v = FakeCloud.video(3_000_000); Config cfg = new Config(); long wall = 1_800_000_000_000L;
  Runner r; SafeNet net;
  @Before public void up() throws Exception {
    c = new FakeCloud(0); dir = Files.createTempDirectory("up").toFile(); String b = "http://127.0.0.1:" + c.port();
    cfg.mailbox = b + "/mail"; cfg.mailboxKey = "mk"; cfg.clientId = "ci"; cfg.clientSecret = "cs"; cfg.refreshToken = "rt"; cfg.tokenUrl = b + "/token"; cfg.youtube = b; cfg.deviceUrl = b + "/device/code"; cfg.chunk = 512 * 1024;
    order("\"visibility\":\"public\""); fresh();
  }
  @After public void down() { c.srv.stop(0); }
  void order(String extra) { c.mail.put("j/job.json", FakeCloud.order(v, extra)); c.mail.put("j/v.mp4", v); }
  void fresh() { net = new SafeNet(p, true); net.everyMs = 0; r = new Runner(p, s, net, new Uploader(cfg, s, dir, () -> wall)); }
  void backToNormal() { assertTrue(p.wifi); assertFalse(p.mobile); assertFalse(p.quiet); assertEquals("null", p.screens.get(p.screens.size() - 1)); assertNull(s.get("before")); assertEquals(0, p.leaks); }

  void uploads() { Runner.End e = r.go("j"); assertEquals(r.message + " " + c.log, Runner.End.DONE, e); }
}
