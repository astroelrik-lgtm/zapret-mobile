package local.zapret.mobile;

import android.content.*;
import android.net.*;
import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** The proxy lives for the whole VPN session. Only new TLS flows see a changed route. */
final class AutoPilot implements Closeable {
    private static final long FRESH=6*60*60*1000L;
    private static final int PERIOD=180;
    private final ScheduledThreadPoolExecutor pool=new ScheduledThreadPoolExecutor(4);
    private final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
    private final SharedPreferences memo;
    private final ConnectivityManager network;
    private final Rules config;
    private final int port,selected;
    private final byte[] secret;
    private final List<Row> rows=new ArrayList<>();
    private volatile int epoch;
    private volatile boolean closed;
    private volatile String networkKey;
    private ScheduledFuture<?> next;
    private volatile boolean busy;
    private volatile String note="Ожидание сети";
    private Network last;
    private final ConnectivityManager.NetworkCallback listener=new ConnectivityManager.NetworkCallback(){
        public void onAvailable(Network n){networkChanged(n);}
        public void onLost(Network n){lost(n);}
    };
    private static final class Row {
        final Probe.Target target;
        final Map<Integer,Probe.Result> results=new ConcurrentHashMap<>();
        volatile int best,failures;
        volatile String status="В очереди";
        volatile boolean success;
        Row(Probe.Target t){target=t;}
    }
    AutoPilot(Context app,Rules rules,int port,byte[] secret,int selected){
        this.config=rules;this.port=port;this.secret=secret;this.selected=selected;
        memo=app.getSharedPreferences("route-cache",0);
        network=app.getSystemService(ConnectivityManager.class);
        for(Probe.Target t:Probe.targets(rules))rows.add(new Row(t));
        pool.setRemoveOnCancelPolicy(true);
    }
    private int forced(Row row){
        int fixed=config.rule(row.target.host);
        return fixed<0?selected:fixed;
    }
    int route(String raw){
        String name=raw.toLowerCase(Locale.ROOT);
        if(name.endsWith("."))name=name.substring(0,name.length()-1);
        int fixed=config.rule(name);
        if(fixed>0)return fixed;
        if(fixed<0&&selected!=0)return 0;
        for(int i=rows.size()-1;i>=0;i--){
            Row row=rows.get(i);
            if(row.target.matches(name)&&forced(row)==0)return row.best;
        }
        return 0;
    }
    private String key(Row r){return networkKey+"."+r.target.host;}
    void start(){
        try{
            network.registerDefaultNetworkCallback(listener);
            networkChanged(network.getActiveNetwork());
        }catch(RuntimeException e){networkChanged(null);}
    }
    private synchronized void lost(Network n){
        if(!closed&&n.equals(last)){
            last=null;cancelRound();note="Нет сети";
            for(Row r:rows){r.success=false;r.status="Нет сети";r.best=0;}
        }
    }
    private synchronized void networkChanged(Network n){
        if(closed||n!=null&&n.equals(last))return;
        last=n;
        cancelRound();
        NetworkCapabilities cap=n==null?null:network.getNetworkCapabilities(n);
        String type=cap==null?"other":cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"wifi":
            cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"mobile":"other";
        networkKey=type+"."+Integer.toHexString(Objects.hash(config.text,config.sites,Profiles.ALL.length));
        for(Row r:rows){
            r.results.clear();r.failures=0;r.success=false;
            int id=memo.getInt(key(r),0);
            r.best=forced(r)>0?forced(r):(id>0&&id<config.profiles.size()?id:0);
            r.status="В очереди";
        }
        int tag=epoch;
        next=pool.schedule(()->begin(tag,false),900,TimeUnit.MILLISECONDS);
    }
    synchronized void runAll(){
        if(!closed&&!busy)begin(epoch,true);
    }
    boolean isBusy(){return busy;}
    private synchronized void begin(int tag,boolean full){
        if(closed||tag!=epoch||busy)return;
        if(next!=null)next.cancel(false);
        busy=true;
        note=full?"Проверка всех стратегий":"Проверка сервисов";
        AtomicInteger left=new AtomicInteger(rows.size());
        for(Row row:rows){
            row.status="В очереди";
            pool.execute(()->{
                try {inspect(row,tag,full);}
                catch(IOException|RuntimeException e){
                    synchronized(this){
                        if(epoch==tag){row.status="Ошибка DNS";row.success=false;}
                    }
                }finally{
                    if(left.decrementAndGet()==0)finish(tag);
                }
            });
        }
    }
    private synchronized void finish(int tag){
        if(tag!=epoch||closed)return;
        busy=false;note="Проверка завершена";
        next=pool.schedule(()->begin(tag,false),PERIOD,TimeUnit.SECONDS);
    }
    private Probe.Result attempt(Row row,int id,byte[] ip,int tag) {
        Socket socket=new Socket(java.net.Proxy.NO_PROXY);
        sockets.add(socket);
        try{
            if(closed||tag!=epoch)return new Probe.Result(-1,"Отменено");
            return Probe.check(socket,port,secret,row.target,id,ip);
        }finally{
            sockets.remove(socket);
            try{socket.close();}catch(IOException ignored){}
        }
    }
    private void inspect(Row row,int tag,boolean full)throws IOException {
        if(epoch!=tag||closed)return;
        List<byte[]> ips=Probe.resolve(row.target.host);
        int fixed=forced(row),prior=row.best;
        long age=System.currentTimeMillis()-memo.getLong(key(row)+".at",0);
        boolean fresh=prior>0&&age>=0&&age<FRESH;
        boolean scan=full||(fixed==0&&!fresh);
        LinkedHashSet<Integer> order=new LinkedHashSet<>();
        if(prior>0)order.add(prior);
        if(fixed>0)order.add(fixed);
        if(fixed==0||full){
            for(int i=40;i<Profiles.ALL.length;i++)order.add(i);
            order.add(Profiles.DIRECT);order.add(8);order.add(15);
            for(int i=1;i<config.profiles.size();i++)order.add(i);
        }
        int best=0,time=Integer.MAX_VALUE,tries=0,tcpFails=0;
        String error="Нет ответа";
        synchronized(this){if(tag!=epoch)return;if(scan)row.results.clear();}
        for(int id:order){
            if(closed||tag!=epoch)return;
            Probe.Result res=attempt(row,id,ips.get(tcpFails%ips.size()),tag);
            if(!res.ok()&&id==prior&&fresh&&fixed==0&&!full&&tag==epoch){
                res=attempt(row,id,ips.get(ips.size()>1?1:0),tag);
                if(!res.ok())scan=true;
            }
            synchronized(this){
                if(tag!=epoch||closed)return;
                row.results.put(id,res);tries++;
                if(res.ok()){
                    tcpFails=0;
                    if(res.ms<time){best=id;time=res.ms;}
                    // Start using a working option immediately while tests finish.
                    if(fixed==0&&(prior==0||!row.success))row.best=best;
                    if(fixed==0||id==fixed)row.success=true;
                }else{
                    error=res.note;
                    if(res.note.startsWith("TCP"))tcpFails++;else tcpFails=0;
                }
                row.status=scan?"Проверено "+tries+" из "+order.size():res.toString();
            }
            // TCP must connect before any TLS profile can take effect.
            if(!full&&tcpFails>=Math.max(3,ips.size())&&best==0)break;
            if(!scan&&res.ok())break;
            if(fixed>0&&!full)break;
            if(tries<order.size())SystemClock.sleep(120);
        }
        synchronized(this){
            if(tag!=epoch||closed)return;
            if(fixed>0){
                Probe.Result r=row.results.get(fixed);
                row.success=r!=null&&r.ok();row.status=r==null?"Нет данных":r.toString();return;
            }
            if(best==0){
                row.success=false;row.failures++;
                row.status=tcpFails>=3?"Нет TCP-соединения":error;
                if(row.failures>=2){row.best=0;memo.edit().remove(key(row)).remove(key(row)+".at").apply();}
                return;
            }
            Probe.Result old=row.results.get(prior);
            if(prior>0&&old!=null&&old.ok()&&old.ms<=time+Math.max(10,time/20))best=prior;
            row.best=best;row.failures=0;row.success=true;row.status=row.results.get(best).toString();
            if(scan)memo.edit().putInt(key(row),best).putLong(key(row)+".at",System.currentTimeMillis()).apply();
        }
    }
    String summary(){
        StringBuilder text=new StringBuilder(note);
        for(Row row:rows){
            text.append("\n").append(row.target.label).append("   •   ").append(row.status);
            int i=row.best;
            if(i>0)text.append("\n").append(config.profiles.get(i).name);
        }
        return text.toString();
    }
    String details(int i){
        Row row=rows.get(i);
        StringBuilder text=new StringBuilder(row.target.host+"   •   "+row.status+"\n");
        for(int k=1;k<config.profiles.size();k++){
            Probe.Result r=row.results.get(k);
            text.append("\n").append(k==row.best?"✓  ":"").append(config.profiles.get(k).name)
                .append("   ·   ").append(r==null?"—":r.toString()).append('\n');
        }
        return text.toString();
    }
    String[] labels(){
        String[] result=new String[rows.size()];
        for(int i=0;i<result.length;i++)result[i]=rows.get(i).target.label;
        return result;
    }
    private void cancelRound(){
        epoch++;busy=false;
        if(next!=null)next.cancel(false);
        pool.getQueue().clear();
        for(Socket s:sockets)try{s.close();}catch(IOException ignored){}
    }
    synchronized void stopCheck(){
        if(!busy||closed)return;
        cancelRound();note="Проверка остановлена";
        for(Row r:rows)r.status="Пауза";
        int tag=epoch;next=pool.schedule(()->begin(tag,false),PERIOD,TimeUnit.SECONDS);
    }
    @Override public synchronized void close(){
        closed=true;cancelRound();pool.shutdownNow();
        try{network.unregisterNetworkCallback(listener);}catch(RuntimeException ignored){}
    }
}
