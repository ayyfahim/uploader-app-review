package up;
import java.io.IOException;
import java.net.*;
import java.util.*;
/** Pretend phone with a fast clock. It shouts if anything touches the internet while Wi-Fi is on. */
public class FakePhone implements Phone {
  public boolean helper = true, wifi = true, mobile = false, quiet = false, held, vpn, signal = true, netWorks = true, stuckWifi, dead;
  public long t = 0; public List<String> ev = new ArrayList<>(); public List<String> screens = new ArrayList<>();
  public int leaks = 0, requests = 0; public Random chaos; public java.util.function.Consumer<FakePhone> onSleep = x -> {}, onState = x -> {};
  public boolean helperAlive() { return helper; } public boolean wifiOn() { return wifi; } public boolean mobileOn() { return mobile; }
  public void setWifi(boolean on) { ev.add("wifi " + on); if (dead) return; if (!(stuckWifi && !on)) wifi = on; }
  public void setMobile(boolean on) { ev.add("mobile " + on); if (!dead) mobile = on; }
  public void quietOthers(boolean on) { ev.add("quiet " + on); quiet = on; } public boolean othersQuiet() { return quiet; }
  public void holdCell() { held = true; } public void dropCell() { held = false; ev.add("drop"); }
  public Gate.State state() { onState.accept(this); if (chaos != null && chaos.nextInt(3000) == 0) wifi = true; if (chaos != null && chaos.nextInt(3000) == 0) signal = false;
    Gate.State s = new Gate.State(); s.wifiSwitchOn = wifi; s.otherInternet = wifi; s.vpn = vpn; s.cellPresent = mobile && signal && held; s.cellWorks = s.cellPresent && netWorks; return s; }
  public HttpURLConnection openOnCell(URL u) throws IOException { requests++; if (wifi) leaks++; if (!mobile || !signal) throw new IOException("no signal"); ev.add("net"); return (HttpURLConnection) u.openConnection(Proxy.NO_PROXY); }
  public void screen(String s) { screens.add(String.valueOf(s)); }
  public long now() { return t; }
  public void sleep(long ms) { t += ms; if (chaos != null && chaos.nextInt(3) == 0) signal = true; onSleep.accept(this); }
}
