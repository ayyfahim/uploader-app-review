package up;
/** The one rule that matters: may we use the internet right now? Null = yes, otherwise the reason why not. */
public final class Gate {
  public static final class State {
    public boolean wifiSwitchOn, otherInternet, vpn, cellPresent, cellWorks;
    public static State safe() { State s = new State(); s.cellPresent = s.cellWorks = true; return s; }
  }
  public static String why(State s) {
    if (s == null) return "phone state unknown";
    if (s.wifiSwitchOn) return "Wi-Fi is on";
    if (s.otherInternet) return "a non-mobile internet connection is up";
    if (s.vpn) return "a VPN is on";
    if (!s.cellPresent) return "no mobile data";
    if (!s.cellWorks) return "mobile data has no internet";
    return null;
  }
}
