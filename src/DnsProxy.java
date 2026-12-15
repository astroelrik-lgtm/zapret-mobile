package local.zapret.mobile;

import android.os.ParcelFileDescriptor;
import android.system.Os;
import io.github.dovecoteescapee.byedpi.core.ByeDpiProxy;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Forward the VPN's ordinary UDP DNS requests to Cloudflare over HTTPS. */
final class DnsProxy extends ByeDpiProxy implements Closeable {
    volatile AutoPilot pilot;
    @Override protected int onProfile(String host){
        AutoPilot p=pilot;
        return p==null?0:p.route(host);
    }
    private static final int HEADER=10; // RFC 1928 UDP header, IPv4
    private final ThreadPoolExecutor pool=new ThreadPoolExecutor(6,6,20,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(42));
    private final Set<ParcelFileDescriptor> pending=new HashSet<>();

    DnsProxy(){ pool.allowCoreThreadTimeOut(true); }

    @Override protected synchronized void onDns(int fd,byte[] packet) {
        if(pool.isShutdown() || packet.length<HEADER+12 || (packet[HEADER+2]&128)!=0)return;
        // Duplicate before returning to the event loop so fd reuse cannot
        // deliver a late reply to a different association.
        final ParcelFileDescriptor socket;
        try { socket=ParcelFileDescriptor.fromFd(fd); }
        catch(IOException e){return;}
        pending.add(socket);
        try { pool.execute(()->resolve(socket,packet)); }
        catch(RejectedExecutionException e){ release(socket); }
    }
    private void resolve(ParcelFileDescriptor socket,byte[] query) {
        try {
            for(String ip:new String[]{"1.1.1.1","1.0.0.1"}){
                if(pool.isShutdown())return;
                byte[] response;
                try { response=exchange(ip,query); }
                catch(IOException|RuntimeException e){continue;}
                synchronized(this){
                    if(!pending.contains(socket))return;
                    try{ Os.write(socket.getFileDescriptor(),response,0,response.length); }
                    catch(Exception ignored){}
                }
                return;
            }
        } finally {release(socket);}
    }
    static byte[] exchange(String ip,byte[] query) throws IOException {
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://"+ip+"/dns-query").openConnection(Proxy.NO_PROXY);
        c.setConnectTimeout(2300);
        c.setReadTimeout(2600);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setRequestMethod("POST");
        c.setRequestProperty("Accept","application/dns-message");
        c.setRequestProperty("Content-Type","application/dns-message");
        c.setDoOutput(true);
        c.setFixedLengthStreamingMode(query.length-HEADER);
        try {
            try(OutputStream out=c.getOutputStream()){
                out.write(query,HEADER,query.length-HEADER);
            }
            if(c.getResponseCode()!=200 || !"application/dns-message".equalsIgnoreCase(c.getContentType()))
                throw new IOException("DNS response");
            byte[] buf=Arrays.copyOf(query,HEADER+4097);
            int n=HEADER;
            try(InputStream in=c.getInputStream()){
                int r;
                while(n<buf.length && (r=in.read(buf,n,buf.length-n))!=-1) n+=r;
            }
            if(n<HEADER+12 || n==buf.length || (buf[HEADER+2]&128)==0)
                throw new IOException("DNS payload");
            buf[HEADER]=query[HEADER];
            buf[HEADER+1]=query[HEADER+1];
            return Arrays.copyOf(buf,n);
        } finally { c.disconnect(); }
    }
    private synchronized void release(ParcelFileDescriptor socket) {
        if(pending.remove(socket))try{socket.close();}catch(IOException ignored){}
    }
    @Override public synchronized void close(){
        pool.shutdownNow();
        for(ParcelFileDescriptor socket:new ArrayList<>(pending))release(socket);
    }
}
