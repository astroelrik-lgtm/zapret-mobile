package local.zapret.mobile;

import io.github.dovecoteescapee.byedpi.core.ByeDpiProxy;
import java.net.*;
import java.util.*;

public class Smoke {
    public static void main(String[] args) throws Exception {
        Set<String> unique = new HashSet<>();
        ByeDpiProxy proxy = new ByeDpiProxy();
        for (int i=0; i<Profiles.ALL.length; ++i) {
            Profiles p = Profiles.ALL[i];
            if (!unique.add(p.flags)) throw new AssertionError("duplicate " + i);
            int port = 35810 + i;
            byte[] key = UUID.randomUUID().toString().replace("-","").getBytes("US-ASCII");
            int fd = proxy.jniCreateSocketWithCommandLine(p.arguments(port, args[0]), key);
            if (fd < 0) throw new AssertionError("bind " + i);
            Thread worker = new Thread(()->proxy.jniStartProxy(fd));
            worker.start();
            try(Socket sock = new Socket("127.0.0.1", port)) {
                sock.setSoTimeout(2000);
                sock.getOutputStream().write(new byte[]{5,1,0});
                if(sock.getInputStream().read()!=5 || sock.getInputStream().read()!=255)
                    throw new AssertionError("SOCKS " + i);
            }
            for(int trial=0; trial<2; ++trial) try(Socket sock = new Socket("127.0.0.1",port)){
                sock.setSoTimeout(2000);
                sock.getOutputStream().write(new byte[]{5,1,2});
                if(sock.getInputStream().read()!=5 || sock.getInputStream().read()!=2) throw new AssertionError("method");
                byte[] request=new byte[36];
                request[0]=1;request[1]=1;request[2]='z';request[3]=32;
                System.arraycopy(key,0,request,4,32);
                if(trial==0) request[4]^=1;
                sock.getOutputStream().write(request);
                if(sock.getInputStream().read()!=1 || sock.getInputStream().read()!=1-trial) throw new AssertionError("auth");
            } finally {
                if(trial==1){
                proxy.jniStopProxy(fd);
                worker.join(2000);}
            }
            if(worker.isAlive()) throw new AssertionError("stop " + i);
            System.out.println("OK " + i);
        }
        if (unique.size()!=14) throw new AssertionError("profile count");
    }
}
