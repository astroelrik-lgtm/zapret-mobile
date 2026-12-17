package local.zapret.mobile;
import android.app.*;
import android.content.*;
import android.net.VpnService;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import io.github.dovecoteescapee.byedpi.core.*;

public class Tunnel extends VpnService {
 static final String STOP="local.zapret.mobile.STOP";
 static volatile boolean active;
 static volatile String status="Отключено";
 static volatile AutoPilot monitor;
 ParcelFileDescriptor tun;
 DnsProxy proxy;
 int fd=-1;
 Thread worker;
 boolean started;
 public int onStartCommand(Intent intent,int flags,int id){
  if(intent!=null && STOP.equals(intent.getAction())){
   disconnect("Отключено");
   return START_NOT_STICKY;
  }
  if(active || worker!=null)return START_NOT_STICKY;
  try {
   NotificationManager nm=getSystemService(NotificationManager.class);
   nm.createNotificationChannel(new NotificationChannel("vpn","Подключение",NotificationManager.IMPORTANCE_LOW));
   PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
   PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Tunnel.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
   startForeground(1,new Notification.Builder(this,"vpn").setSmallIcon(android.R.drawable.stat_sys_upload_done)
     .addAction(new Notification.Action.Builder(null,"Отключить",stop).build())
     .setContentTitle("Zapret Mobile").setContentText("Локальный VPN • нажмите для управления").setContentIntent(open).setOngoing(true).build());
   SharedPreferences prefs=getSharedPreferences("prefs",0);
   Builder b=new Builder().setSession("Zapret Mobile").setConfigureIntent(open).setMtu(1500)
    .addAddress("10.10.10.10",32).addRoute("0.0.0.0",0).addDnsServer("1.1.1.1");
   // Excluding our own UID keeps the proxy's outbound sockets out of the TUN.
   boolean all=Apps.all(prefs);
   int count=0;
   if(all){
    b.addDisallowedApplication(getPackageName());
   }else{
    for(String idName:Apps.selected(prefs)){
     if(getPackageName().equals(idName))continue;
     try{b.addAllowedApplication(idName);count++;}
     catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
    }
    if(count==0)throw new IOException("Выберите установленное приложение");
   }
   Rules rules=SettingsPanel.read(prefs);
   int mode=all?0:rules.find(prefs.getString("strategy",""));
   if(mode<0)mode=Profiles.fromOldMode(prefs.getInt("mode",0));
   int port=20000+new java.security.SecureRandom().nextInt(30000);
   File hosts=new File(getFilesDir(),"hosts.txt");
   try(InputStream in=getAssets().open("hosts.txt")){
    Files.copy(in,hosts.toPath(),StandardCopyOption.REPLACE_EXISTING);
   }
   String[] args=Profiles.bundle(rules.profiles,mode,port,hosts.getAbsolutePath());
   File cfg=new File(getCacheDir(),"tun.yaml");
   String password=UUID.randomUUID().toString().replace("-","");
   String data="misc:\n  task-stack-size: 81920\nsocks5:\n  mtu: 8500\n  address: 127.0.0.1\n  port: "+port+"\n  udp: udp\n  username: z\n  password: '" + password + "'\n";
   Files.write(cfg.toPath(),data.getBytes("UTF-8"));
   tun=b.establish();
   if(tun==null)throw new IOException("Разрешите VPN и повторите");
   proxy=new DnsProxy();
   monitor=new AutoPilot(this,rules,port,password.getBytes("US-ASCII"),mode);
   proxy.pilot=monitor;
   fd=proxy.jniCreateSocketWithCommandLine(args,password.getBytes("US-ASCII"));
   if(fd<0)throw new IOException("Ошибка локального прокси");
   final int socket=fd;
   final DnsProxy session=proxy;
   final Thread thread=new Thread(()->{
    session.jniStartProxy(socket);
    Thread finished=Thread.currentThread();
    new Handler(Looper.getMainLooper()).post(()->{
     if(worker==finished){fd=-1;disconnect("Прокси остановлен");}
    });
   });
   worker=thread;
   worker.start();
   TProxyService.TProxyStartService(cfg.getAbsolutePath(),tun.getFd());
   started=true;
   status=all?"VPN включён • все приложения":"VPN включён • приложений "+count;
   active=true;
   monitor.start();
  }catch(Exception|LinkageError e){
   disconnect(e instanceof IOException?e.getMessage():"Не удалось запустить VPN");
  }
  return START_NOT_STICKY;
 }
 public void onRevoke(){
  new Handler(Looper.getMainLooper()).post(()->disconnect("Разрешение VPN отозвано"));
 }
 // Android may keep a VPN service bound after stopSelf(). Close the
 // session before asking the framework to dispose of the service.
 private void disconnect(String message){
  closeSession();
  status=message;
  stopSelf();
 }
 private void closeSession(){
  AutoPilot checks=monitor;monitor=null;
  if(checks!=null)checks.close();
  Thread previous=worker;
  worker=null;
  if(started){
   started=false;
   try{TProxyService.TProxyStopService();}catch(LinkageError ignored){}
  }
  new File(getCacheDir(),"tun.yaml").delete();
  if(tun!=null)try{tun.close();}catch(IOException ignored){}
  tun=null;
  int old=fd;fd=-1;
  if(proxy!=null)proxy.close();
  if(old>=0 && previous!=null){
   proxy.jniStopProxy(old);
   try{previous.join(750);}catch(InterruptedException e){Thread.currentThread().interrupt();}
  }
  proxy=null;
  if(active)status="Отключено";
  active=false;
  stopForeground(STOP_FOREGROUND_REMOVE);
 }
 public void onDestroy(){
  closeSession();
  super.onDestroy();
 }
}



