package io.github.dovecoteescapee.byedpi.core;
public class ByeDpiProxy {
 static {System.loadLibrary("byedpi");}
 public native int jniCreateSocketWithCommandLine(String[] args, byte[] secret);
 public native int jniStartProxy(int fd);
 public native int jniStopProxy(int fd);
 protected void onDns(int fd, byte[] packet) {}
 protected int onProfile(String host){ return 0; }
}
