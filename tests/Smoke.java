package local.zapret.mobile;

import io.github.dovecoteescapee.byedpi.core.ByeDpiProxy;
import java.net.*;
import java.io.DataInputStream;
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
        if (unique.size()!=Profiles.ALL.length) throw new AssertionError("profile count");
        Rules rules=new Rules("Custom = -s 7+s -d 11+s","example.org = Custom");
        byte[] key=UUID.randomUUID().toString().replace("-","").getBytes("US-ASCII");
        int fd=proxy.jniCreateSocketWithCommandLine(Profiles.bundle(rules.profiles,0,35899,args[0]),key);
        if(fd<0)throw new AssertionError("bundle");
        Thread group=new Thread(()->proxy.jniStartProxy(fd));
        group.start();
        try {
            for(int i=1;i<=rules.profiles.size();i++)try(Socket s=new Socket("127.0.0.1",35899)){
                s.setSoTimeout(2000);
                s.getOutputStream().write(new byte[]{5,1,2});
                DataInputStream in=new DataInputStream(s.getInputStream());
                if(in.readUnsignedShort()!=0x502)throw new AssertionError("method");
                byte[] auth=new byte[37];
                auth[0]=1;auth[1]=2;auth[2]='z';auth[3]=(byte)i;auth[4]=32;
                System.arraycopy(key,0,auth,5,32);s.getOutputStream().write(auth);
                if(i==rules.profiles.size()){
                    if(in.read()!=-1)throw new AssertionError("accepted unknown ID");
                }else if(in.readUnsignedShort()!=256)throw new AssertionError("profile auth "+i);
            }
        }finally{proxy.jniStopProxy(fd);group.join(2000);}
        if(group.isAlive())throw new AssertionError("bundle stop");
        System.out.println("OK bundle");
    }
}
