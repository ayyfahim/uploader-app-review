package up.app;
import android.content.*;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import up.NumberStep;
import up.Trigger;
/** Android wakes this for a text message. Checks it with no internet. Not ours -> the app is gone again in a blink. */
public final class SmsReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    String job = null;
    if (Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(i.getAction())) {
      StringBuilder b = new StringBuilder(); SmsMessage[] all = Telephony.Sms.Intents.getMessagesFromIntent(i);
      if (all != null) for (SmsMessage m : all) if (m != null) b.append(m.getMessageBody());
      Prefs p = new Prefs(c);
      if (UploadService.numbering) { if (NumberStep.JOB.equals(Trigger.accept(b.toString(), p.get("triggerKey"), System.currentTimeMillis() / 60000, p))) p.put(NumberStep.SEEN, "1"); return; } // set-up: the test text arrived
      if (!UploadService.busy || UploadService.tidying) job = Trigger.accept(b.toString(), p.get("triggerKey"), System.currentTimeMillis() / 60000, p);
    }
    if (NumberStep.JOB.equals(job)) job = null; // a late test text never starts anything
    if (job != null && UploadService.later(job)) return; // a clean-up is running: this upload starts right after it
    if (job != null) { UploadService.busy = true; try { c.startForegroundService(new Intent(c, UploadService.class).putExtra("job", job)); } catch (RuntimeException e) { UploadService.busy = false; new Prefs(c).put("last", "Android refused to start: " + e); Bye.now(); } }
    else Bye.now();
  }
}
