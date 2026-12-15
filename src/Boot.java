package local.zapret.mobile;
import android.content.*;
import android.net.VpnService;
public class Boot extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
  if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && c.getSharedPreferences("prefs",0).getBoolean("boot",false) && VpnService.prepare(c)==null)
   try {c.startForegroundService(new Intent(c,Tunnel.class));} catch(RuntimeException ignored){}
 }
}
