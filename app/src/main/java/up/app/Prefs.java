package up.app;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;
import up.BuildConfig;
import up.Config;
import up.Store;
/** The app's notebook. Secrets are locked with a key that lives in the phone's secure chip and never leaves it. */
final class Prefs implements Store {
  static final List<String> SECRET = Arrays.asList("mailboxKey", "clientSecret", "refreshToken", "triggerKey");
  final SharedPreferences p;
  Prefs(Context c) { p = c.getSharedPreferences("up", Context.MODE_PRIVATE); }
  static boolean test(Context c) { return BuildConfig.DEBUG && new Prefs(c).get("testServer") != null; }
  private static SecretKey key() throws Exception {
    KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null); if (k.containsAlias("up")) return (SecretKey) k.getKey("up", null);
    KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    g.init(new KeyGenParameterSpec.Builder("up", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()); return g.generateKey();
  }
  public String get(String k) {
    String v = p.getString(k, null); if (v == null || !SECRET.contains(k)) return v;
    try { byte[] b = Base64.decode(v, Base64.NO_WRAP); Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, b, 0, 12)); return new String(c.doFinal(b, 12, b.length - 12), StandardCharsets.UTF_8); }
    catch (Exception e) { return null; }
  }
  public void put(String k, String v) {
    SharedPreferences.Editor e = p.edit();
    if (v == null) e.remove(k);
    else if (!SECRET.contains(k)) e.putString(k, v);
    else try { Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key()); byte[] iv = c.getIV(), d = c.doFinal(v.getBytes(StandardCharsets.UTF_8)), a = Arrays.copyOf(iv, 12 + d.length); System.arraycopy(d, 0, a, 12, d.length); e.putString(k, Base64.encodeToString(a, Base64.NO_WRAP)); }
    catch (Exception x) { throw new IllegalStateException("could not lock the secret", x); }
    e.commit(); // really on disk before we go on
  }
  /** The set-up code from the cloud: UP1.<base64 of a small list>. Returns null if fine, else what is wrong. */
  String setup(String code) {
    try {
      code = code.replaceAll("\\s+", ""); if (!code.startsWith("UP1.")) return "That is not a set-up code";
      JSONObject j = new JSONObject(new String(Base64.decode(code.substring(4), Base64.URL_SAFE), StandardCharsets.UTF_8));
      String[] want = {"mailbox", "mailboxKey", "triggerKey", "clientId", "clientSecret"};
      for (String k : want) if (j.optString(k).isEmpty()) return "The code is missing: " + k;
      boolean t = BuildConfig.DEBUG && j.has("testServer");
      if (!t && !j.getString("mailbox").startsWith("https://")) return "The mailbox address must start with https://";
      if (j.getString("triggerKey").length() < 32) return "The trigger key is too short";
      for (String k : want) put(k, j.getString(k));
      put("askNumber", j.optBoolean("askNumber") ? "1" : null); put(up.NumberStep.OK, null); // codes for the endpoint: the phone tells its own number
      if (!j.optString("refreshToken").isEmpty()) { put("refreshToken", j.getString("refreshToken")); put("channel", j.optString("channel", "?")); } // sign-in already done elsewhere
      put("testServer", t ? j.getString("testServer") : null); return null;
    } catch (Exception e) { return "The code is damaged. Copy all of it."; }
  }
  Config config() {
    Config c = new Config(); c.mailbox = get("mailbox"); c.mailboxKey = get("mailboxKey"); c.clientId = get("clientId"); c.clientSecret = get("clientSecret"); c.refreshToken = get("refreshToken");
    if (BuildConfig.DEBUG && get("testServer") != null) { String t = get("testServer"); c.mailbox = t + "/mail"; c.tokenUrl = t + "/token"; c.deviceUrl = t + "/device/code"; c.youtube = t; c.chunk = 1024 * 1024; }
    return c;
  }
}
