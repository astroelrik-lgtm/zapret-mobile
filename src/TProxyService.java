package io.github.dovecoteescapee.byedpi.core;
public class TProxyService {
 static {System.loadLibrary("hev-socks5-tunnel");}
 public static native void TProxyStartService(String path,int fd);
 public static native void TProxyStopService();
 public static native long[] TProxyGetStats();
}
