package up;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
/** Everything the logic needs from the phone. Real one: AndroidPhone. Test one: FakePhone. */
public interface Phone {
  boolean helperAlive();
  boolean wifiOn();
  boolean mobileOn();
  void setWifi(boolean on);
  void setMobile(boolean on);
  void quietOthers(boolean on);      // stop other apps' background internet during the upload
  boolean othersQuiet();
  void holdCell();                   // ask Android for a mobile-only connection
  void dropCell();
  Gate.State state();
  HttpURLConnection openOnCell(URL u) throws IOException; // must be tied to mobile data
  void screen(String text);          // full-screen "don't touch" cover; null hides it
  long now();                        // steady clock, ms
  void sleep(long ms);
}
