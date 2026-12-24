package org.durephone.mobile;

import android.accessibilityservice.*;
import android.view.accessibility.*;
import android.app.KeyguardManager;
import android.graphics.*;
import android.content.Intent;
import android.os.SystemClock;
import java.util.List;

// Only the explicitly selected foreground app. Never inspect node text or dispatch global actions.
public final class Point extends AccessibilityService {
  static volatile Point instance;
  private long busyUntil;
  protected void onServiceConnected(){instance=this;}
  public void onAccessibilityEvent(AccessibilityEvent e){}
  public void onInterrupt(){busyUntil=SystemClock.uptimeMillis()+1000;}
  @Override public boolean onUnbind(Intent i){instance=null;return super.onUnbind(i);}
  public void onDestroy(){instance=null;super.onDestroy();}
  void touch(String target,int width,int height,int[] p){
    if(target==null||target.isEmpty()||target.equals(getPackageName())||!Cast.active||
       SystemClock.uptimeMillis()<busyUntil||getSystemService(KeyguardManager.class).isKeyguardLocked())return;
    List<AccessibilityWindowInfo> windows=getWindows();
    if(windows==null||windows.isEmpty())return;
    Rect bounds=new Rect();
    AccessibilityWindowInfo app=null;
    for(AccessibilityWindowInfo w:windows){
      if(w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION && w.isActive()&&w.isFocused()){
        if(app!=null)return;
        app=w;
      }
    }
    if(app==null||app.getDisplayId()!=0||app.isInPictureInPictureMode())return;
    AccessibilityNodeInfo root=app.getRoot();
    if(root==null||!target.contentEquals(String.valueOf(root.getPackageName())))return;
    app.getBoundsInScreen(bounds);
    if(Math.abs(bounds.width()-width)>2||Math.abs(bounds.height()-height)>2)return;
    int x=bounds.left+p[0]*width/10000,y=bounds.top+p[1]*height/10000;
    int ex=bounds.left+p[2]*width/10000,ey=bounds.top+p[3]*height/10000;
    Rect safe=new Rect(bounds);safe.inset(8,8);
    if(!safe.contains(x,y)||!safe.contains(ex,ey))return;
    Rect trail=new Rect(Math.min(x,ex),Math.min(y,ey),Math.max(x,ex)+1,Math.max(y,ey)+1);
    for(AccessibilityWindowInfo w:windows){
      if(w.getId()==app.getId()||w.getLayer()<=app.getLayer())continue;
      Rect area=new Rect();w.getBoundsInScreen(area);
      if(Rect.intersects(area,trail))return;
    }
    Path path=new Path();path.moveTo(x,y);if(ex!=x||ey!=y)path.lineTo(ex,ey);
    GestureDescription gesture=new GestureDescription.Builder()
      .addStroke(new GestureDescription.StrokeDescription(path,0,p[4])).build();
    if(dispatchGesture(gesture,null,null))busyUntil=SystemClock.uptimeMillis()+p[4]+35;
  }
}
