package local.zapret.mobile;
import io.github.dovecoteescapee.byedpi.core.ByeDpiProxy;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
public final class Bench {
 public static void main(String[] args)throws Exception {
  ByeDpiProxy proxy=new ByeDpiProxy();
  byte[] key=UUID.randomUUID().toString().replace("-","").getBytes("US-ASCII");
  int port=35898;
  Profiles[] catalog=args.length>1&&args[1].equals("legacy")?Profiles.LEGACY:Profiles.ALL;
  int fd=proxy.jniCreateSocketWithCommandLine(Profiles.bundle(Arrays.asList(catalog),0,port,args[0]),key);
  if(fd<0)throw new AssertionError("bind");
  Thread worker=new Thread(()->proxy.jniStartProxy(fd));worker.start();
  ExecutorService pool=Executors.newFixedThreadPool(5);
  try {
   List<Probe.Target> targets=new ArrayList<>(Probe.targets(new Rules("","")));
   if(args.length>2 && args[2].matches("rr?[0-9]{1,3}---sn-[a-z0-9-]+[.]googlevideo[.]com"))
       targets.set(4,new Probe.Target("Video",args[2],"/","googlevideo.com"));
   for(Probe.Target t:targets)pool.submit(()->{
    try{
     List<byte[]> ips=Probe.resolve(t.host);
     List<Integer> ids=new ArrayList<>();
     for(int i=1;i<catalog.length;i++)ids.add(i);
     for(int pass=1;pass<=2;pass++){
      Collections.shuffle(ids,new Random(pass*1234L));
      for(int id:ids){
       Probe.Result r=Probe.check(new Socket(Proxy.NO_PROXY),port,key,t,id,ips.get((pass-1)%ips.size()));
       System.out.println(t.host+" "+pass+" "+id+" "+r.tcp+" "+r.ms+" "+r.note);
       Thread.sleep(120);
      }
     }
    }catch(Exception e){System.out.println(t.host+" error "+e);}
   });
   pool.shutdown();pool.awaitTermination(15,TimeUnit.MINUTES);
  }finally{pool.shutdownNow();proxy.jniStopProxy(fd);worker.join(2500);}
 }
}
