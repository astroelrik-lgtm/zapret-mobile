package local.zapret.mobile;

import java.io.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.*;

/** End-to-end checks through the very same local proxy as the VPN. */
final class Probe {
    static final class Target {
        final String label,host,path;
        final List<String> domains;
        Target(String label,String host,String path,String... domains){
            this.label=label;this.host=host;this.path=path;
            this.domains=Arrays.asList(domains);
        }
        boolean media(){return domains.contains("googlevideo.com") && host.endsWith(".googlevideo.com");}
        boolean matches(String name){
            for(String domain:domains)if(name.equals(domain)||name.endsWith("."+domain))return true;
            return false;
        }
        boolean accepts(int status){
            if(path.equals("/generate_204"))return status==204;
            if(path.contains("/gateway"))return status==200;
            // A Google video edge has no content at /. This only measures reachability.
            if(media() && status==404)return true;
            // GET on this API root is deliberately rejected; a valid TLS reply is expected.
            if(host.equals("youtubei.googleapis.com")&&status==405)return true;
            return status>=200&&status<400;
        }
    }
    static List<Target> targets(Rules rules){
        List<Target> items=new ArrayList<>(Arrays.asList(
            new Target("YouTube","www.youtube.com","/generate_204","youtube.com","youtu.be","ytimg.com"),
            new Target("Telegram · сайт","telegram.org","/","telegram.org","t.me","telegram.me"),
            new Target("Discord","discord.com","/api/v10/gateway","discord.com","discordapp.com","discord.gg","discordapp.net"),
            new Target("X","x.com","/","x.com","twitter.com","twimg.com"),
            new Target("YouTube · видеосервер","redirector.googlevideo.com","/","googlevideo.com"),
            new Target("YouTube · API","youtubei.googleapis.com","/","youtubei.googleapis.com","youtube.googleapis.com")
        ));
        for(String host:rules.checks){
            boolean exists=false;
            for(Target t:items)if(t.host.equals(host))exists=true;
            if(!exists)items.add(new Target(host,host,"/",host));
        }
        return items;
    }
    static boolean global(byte[] address){
        if(address.length!=4)return false;
        int a=address[0]&255,b=address[1]&255,c=address[2]&255;
        return !(a==0||a==10||a==127||a>=224||a==169&&b==254||a==172&&b>=16&&b<=31
            ||a==192&&(b==168||b==0||b==88&&c==99)||a==100&&b>=64&&b<=127
            ||a==198&&(b==18||b==19||b==51&&c==100)||a==203&&b==0&&c==113);
    }
    private static void skipName(DataInputStream in)throws IOException {
        for(int steps=0;steps<=127;steps++){
            int length=in.readUnsignedByte();
            if(length==0)return;
            if((length&192)==192){in.readUnsignedByte();return;}
            if(length>63||in.skipBytes(length)!=length)throw new IOException();
        }
        throw new IOException();
    }
    static List<byte[]> answers(byte[] data)throws IOException {
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
        in.skipBytes(12);
        if((in.readUnsignedShort()&0x800f)!=0x8000||in.readUnsignedShort()!=1)throw new IOException();
        int n=in.readUnsignedShort();
        in.readInt();skipName(in);in.readInt();
        List<byte[]> addresses=new ArrayList<>();
        for(int i=0;i<n&&addresses.size()<4;i++){
            skipName(in);
            int kind=in.readInt();
            in.readInt();
            int len=in.readUnsignedShort();
            if(kind==65537&&len==4){
                byte[] ip=new byte[4]; in.readFully(ip);
                if(global(ip))addresses.add(ip);
            }else if(in.skipBytes(len)!=len)throw new IOException();
        }
        if(addresses.isEmpty())throw new IOException();
        return addresses;
    }
    static List<byte[]> resolve(String host)throws IOException {
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(buf);
        d.write(new byte[12]);d.writeShort(256);d.writeShort(1);d.write(new byte[6]);
        for(String label:host.split("\\.")){ d.writeByte(label.length()); d.writeBytes(label); }
        d.writeByte(0);d.writeShort(1);d.writeShort(1);
        for(String server:new String[]{"1.1.1.1","1.0.0.1"}){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            try{return answers(DnsProxy.exchange(server,buf.toByteArray()));}
            catch(IOException ignored){}
        }
        throw new UnknownHostException(host);
    }
    static final class Result {
        final int ms,tcp;
        final String note;
        Result(int ms,String note){this(ms,note,-1);}
        Result(int ms,String note,int tcp){this.ms=ms;this.note=note;this.tcp=tcp;}
        boolean ok(){return ms>=0;}
        public String toString(){return ok()?"TCP "+tcp+" мс · HTTPS "+ms+" мс":note;}
    }
    static Result check(Socket socket,int port,byte[] secret,Target t,int id,byte[] ip) {
        long start=System.nanoTime();
        String phase="Прокси";
        try(Socket s=socket){
            if(!global(ip)||id<1||id>=96||secret.length!=32)return new Result(-1,"Адрес");
            s.connect(new InetSocketAddress("127.0.0.1",port),1200);
            s.setSoTimeout(4200);
            s.setTcpNoDelay(true);
            OutputStream out=s.getOutputStream();
            DataInputStream in=new DataInputStream(s.getInputStream());
            out.write(new byte[]{5,1,2});
            if(in.readUnsignedShort()!=0x502)throw new IOException();
            byte[] auth=new byte[37];
            auth[0]=1;auth[1]=2;auth[2]='z';auth[3]=(byte)id;auth[4]=32;
            System.arraycopy(secret,0,auth,5,32);out.write(auth);
            if(in.readUnsignedShort()!=256)throw new IOException();
            phase="TCP";
            long tcpStart=System.nanoTime();
            out.write(new byte[]{5,1,0,1,ip[0],ip[1],ip[2],ip[3],1,(byte)187});
            byte[] reply=new byte[4];in.readFully(reply);
            if(reply[0]!=5||reply[1]!=0)throw new IOException();
            if(reply[3]!=1&&reply[3]!=4)throw new IOException();
            in.readFully(new byte[reply[3]==1?6:18]);
            phase="TLS";
            int tcp=(int)Math.round((System.nanoTime()-tcpStart)/1000000.0);
            try(SSLSocket tls=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(s,t.host,443,true)){
                tls.setSoTimeout(4200);
                SSLParameters params=tls.getSSLParameters();
                params.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(params);tls.startHandshake();
                phase="HTTP";
                tls.getOutputStream().write(("GET "+t.path+" HTTP/1.1\r\nHost: "+t.host+
                    "\r\nUser-Agent: ZapretMobile/0.7\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
                byte[] b=new byte[12];new DataInputStream(tls.getInputStream()).readFully(b);
                String line=new String(b,"US-ASCII");
                if(!line.matches("HTTP/1\\.[01] [0-9]{3}"))throw new IOException();
                int status=Integer.parseInt(line.substring(9));
                return new Result(t.accepts(status)?(int)((System.nanoTime()-start)/1000000):-1,"HTTP "+status,tcp);
            }
        }catch(SocketTimeoutException e){return new Result(-1,phase+" • тайм-аут");}
        catch(IOException|RuntimeException e){return new Result(-1,phase);}
    }
}
