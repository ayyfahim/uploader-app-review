package up;
/** Filled in once at set-up, stored only on the phone. */
public class Config {
  public String mailbox, mailboxKey, clientId, clientSecret, refreshToken;
  public String tokenUrl = "https://oauth2.googleapis.com/token", youtube = "https://youtube.googleapis.com", deviceUrl = "https://oauth2.googleapis.com/device/code";
  public int chunk = 8 * 1024 * 1024; // YouTube wants a multiple of 256 KB
}
