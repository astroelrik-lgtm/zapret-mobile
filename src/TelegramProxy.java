package local.zapret.mobile;

import java.net.*;
import java.util.*;
import java.util.regex.*;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;

/** MTProxy links are opened only in Telegram after a user action. */
final class TelegramProxy {
    final String host,secret;
    final int port;
    private static final Pattern LINK=Pattern.compile("(?:tg://proxy|https://t\\.me/proxy)\\?[^\\s\"'<>]+");
    private TelegramProxy(String h,int p,String s){host=h;port=p;secret=s;}
    String address(){return host+":"+port;}
    String link(){return "tg://proxy?server="+host+"&port="+port+"&secret="+secret;}
    static TelegramProxy parse(String link){
        if(link.length()>1024||!LINK.matcher(link).matches())throw new IllegalArgumentException();
        Map<String,String> params=new HashMap<>();
        for(String pair:link.substring(link.indexOf('?')+1).split("&",-1)){
            String[] parts=pair.split("=",-1);
            if(parts.length!=2||params.put(parts[0],parts[1])!=null)throw new IllegalArgumentException();
        }
        String host=params.get("server"),port=params.get("port"),secret=params.get("secret");
        if(params.size()!=3||host==null||port==null||secret==null)throw new IllegalArgumentException();
        host=host.toLowerCase(Locale.ROOT);
        if(host.length()>253||!host.matches("[a-z0-9.-]+")||!host.contains(".")||
            !port.matches("[0-9]{1,5}")||!secret.matches("(?i)(?:dd)?[0-9a-f]{32}|(?i)ee[0-9a-f]{32}(?:[0-9a-f]{2}){1,253}"))
            throw new IllegalArgumentException();
        for(String label:host.split("\\.",-1))
            if(label.isEmpty()||label.length()>63||label.startsWith("-")||label.endsWith("-"))throw new IllegalArgumentException();
        if(host.matches("[0-9.]+")){
            String[] octets=host.split("\\.");
            if(octets.length!=4)throw new IllegalArgumentException();
            byte[] ip=new byte[4];
            for(int i=0;i<4;i++){
                if(!octets[i].matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(octets[i])>255)throw new IllegalArgumentException();
                ip[i]=(byte)Integer.parseInt(octets[i]);
            }
            if(!Probe.global(ip))throw new IllegalArgumentException();
        }else if(!host.matches(".+\\.[a-z]{2,63}")||host.matches(".*\\.(local|internal|lan|home|localhost|arpa)"))
            throw new IllegalArgumentException();
        int n=Integer.parseInt(port);
        if(n<1||n>65535)throw new IllegalArgumentException();
        return new TelegramProxy(host,n,secret);
    }
    static List<TelegramProxy> read(String text){
        if(text.length()>16384)throw new IllegalArgumentException();
        Map<String,TelegramProxy> list=new LinkedHashMap<>();
        for(String s:text.trim().split("\\s+")){
            if(s.isEmpty())continue;
            TelegramProxy p=parse(s);list.put(p.address(),p);
            if(list.size()>12)throw new IllegalArgumentException();
        }
        return new ArrayList<>(list.values());
    }
    static String encode(List<TelegramProxy> all){
        StringBuilder text=new StringBuilder();
        for(TelegramProxy p:all)text.append(p.link()).append('\n');
        return text.toString();
    }
    int check(){
        try{
            for(InetAddress addr:InetAddress.getAllByName(host)){
                if(!Probe.global(addr.getAddress()))continue;
                try(Socket s=new Socket(Proxy.NO_PROXY)){
                    long t=System.nanoTime();
                    s.connect(new InetSocketAddress(addr,port),2400);
                    return (int)((System.nanoTime()-t)/1000000);
                }
            }
        }catch(IOException|RuntimeException ignored){}
        return -1;
    }
    static List<TelegramProxy> published(String page,boolean knox){
        Matcher m=LINK.matcher(page.replace("&amp;","&"));
        Map<String,TelegramProxy> seen=new LinkedHashMap<>();
        while(m.find()){
            try{
                TelegramProxy p=parse(m.group());
                if(knox?p.host.equals("russia.knox-proxy.world")&&p.port==4515:
                       p.host.matches("mt[0-9]{1,2}\\.telehelp\\.one")&&p.port==443)seen.put(p.address(),p);
            }catch(IllegalArgumentException ignored){}
        }
        List<TelegramProxy> list=new ArrayList<>(seen.values());
        Collections.reverse(list);
        return list.subList(0,Math.min(list.size(),6));
    }
    static List<TelegramProxy> fetch(boolean knox)throws IOException{
        String path=knox?"ProxyFree_Ru":"ProxyFreeMTProto";
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://t.me/s/"+path).openConnection(Proxy.NO_PROXY);
        c.setConnectTimeout(3200);c.setReadTimeout(3500);c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        try{
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream body=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;){
                    if(body.size()+n>524288||Thread.currentThread().isInterrupted())throw new IOException();
                    body.write(buf,0,n);
                }
                return published(body.toString("UTF-8"),knox);
            }
        }finally{c.disconnect();}
    }
}
