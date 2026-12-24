package org.durephone.mobile;

final class Core {
  static { System.loadLibrary("durephone"); }
  static native String open(String addr,String team);
  static native String members();
  static native void permit(int id,int role);
  static native void stop();
  static native void frame(byte[] jpeg);
  static native void keep();
  static native String input();
  static void blank(){frame(new byte[0]);}
}
