package up;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.*;
public class ChaosTest extends ChaosBase {
  /** 300 trips with random dropped signal, Wi-Fi popping on, busy servers, cut downloads. */
  @Test(timeout = 100000) public void chaos() {
    int done = 0, gave = 0;
    for (int i = Integer.getInteger("from", 0); i < Integer.getInteger("to", 60); i++) {
      c.sess.clear(); c.videos.clear(); c.meta.clear(); c.log.clear(); c.chaos = new Random(i); c.chaosPct = 25; c.loseFinalAnswer = i % 5 == 0;
      p = new FakePhone(); p.chaos = new Random(i); s = new Mem(); fresh(); Runner.End e = r.go("j");
      assertEquals("trip " + i, 0, p.leaks); assertTrue("trip " + i + " uploaded " + c.videos.size(), c.videos.size() <= 1); assertTrue(p.wifi); assertFalse(p.mobile); assertNull(s.get("before"));
      if (e == Runner.End.DONE) { done++; assertArrayEquals(v, c.videos.values().iterator().next()); } else { gave++; assertEquals(r.message, Runner.End.NO_DATA, e); }
    }
    System.out.println("CHAOS finished=" + done + " gave up safely=" + gave); assertTrue(done > gave);
  }
}
