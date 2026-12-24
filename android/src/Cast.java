package org.durephone.mobile;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.WindowManager;
import org.json.JSONArray;
import java.io.ByteArrayOutputStream;

// No persistent consent tokens. Each session is started via Android's share sheet.
public final class Cast extends Service {
  static volatile boolean active;
  private final Handler ui=new Handler(Looper.getMainLooper());
  private final HandlerThread capture=new HandlerThread("DurePhone frames");
  private Handler worker;
  private MediaProjection projection;
  private VirtualDisplay display;
  private volatile ImageReader reader;
  private volatile boolean running,visible;
  private volatile int width,height;
  private long last;
  private String target="";
  private final Object gate=new Object();
  public IBinder onBind(Intent i){return null;}
  private final MediaProjection.Callback cb=new MediaProjection.Callback(){
    @Override public void onStop(){end();}
    @Override public void onCapturedContentVisibilityChanged(boolean v){
      synchronized(gate){visible=v;if(!v)Core.blank();}
    }
    @Override public void onCapturedContentResize(int w,int h){
      if(!running||display==null||w<=0||h<=0)return;
      try{resize(w,h);}catch(Exception ex){end();}
    }
  };
  private final Runnable controls=new Runnable(){
    @Override public void run(){
      if(!running)return;
      try{
        if(visible && !getSystemService(KeyguardManager.class).isKeyguardLocked()) Core.keep();
        else { Core.blank(); ui.postDelayed(this,100); return; }
        String cmd=Core.input();
        Point service=Point.instance;
        if(visible&&service!=null&&!target.isEmpty()&&!cmd.isEmpty()){
          JSONArray a=new JSONArray(cmd);int[] v=new int[5];
          for(int j=0;j<5;j++)v[j]=a.getInt(j);
          service.touch(target,width,height,v);
        }
      }catch(Exception ignored){}
      ui.postDelayed(this,40);
    }
  };
  public int onStartCommand(Intent i,int flags,int id){
    if(i==null||"end".equals(i.getAction())){end();return START_NOT_STICKY;}
    if(running)return START_NOT_STICKY;
    try{
      NotificationManager nm=getSystemService(NotificationManager.class);
      nm.createNotificationChannel(new NotificationChannel("cast","화면 공유 중",NotificationManager.IMPORTANCE_LOW));
      PendingIntent stop=PendingIntent.getService(this,3,new Intent(this,Cast.class).setAction("end"),PendingIntent.FLAG_IMMUTABLE);
      target=i.getStringExtra("target");if(target==null)target="";
      Intent approval=i.getParcelableExtra("approval",Intent.class);
      Notification n=new Notification.Builder(this,"cast")
        .setContentTitle("두레폰 · 화면 공유 중")
        .setContentText(target.isEmpty()?"보기 전용 · 누르면 모두 종료":"조작 허용 중 · 누르면 모두 종료")
        .setOngoing(true).setSmallIcon(R.drawable.mark).setContentIntent(stop)
        .addAction(new Notification.Action.Builder(null,"공유 종료",stop).build()).build();
      startForeground(71,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
      if(approval==null||Core.members().isEmpty()||!nm.areNotificationsEnabled()){end();return START_NOT_STICKY;}
      projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,approval);
      projection.registerCallback(cb,ui);
      capture.start();worker=new Handler(capture.getLooper());
      running=true;visible=true;active=true;
      Rect size=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
      resize(size.width(),size.height());ui.post(controls);
    }catch(Exception e){end();}
    return START_NOT_STICKY;
  }
  private void resize(int w,int h){
    synchronized(gate){
      width=w;height=h;Core.blank();
      double factor=Math.min(1.0,1800.0/Math.max(w,h));int outW=Math.max(2,((int)(w*factor))&~1),outH=Math.max(2,((int)(h*factor))&~1);
      ImageReader before=reader;
      reader=ImageReader.newInstance(outW,outH,PixelFormat.RGBA_8888,3);
      reader.setOnImageAvailableListener(this::sendFrame,worker);
      int dpi=getResources().getDisplayMetrics().densityDpi;
      if(display==null)display=projection.createVirtualDisplay("DurePhone",outW,outH,dpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,ui);
      else{display.resize(outW,outH,dpi);display.setSurface(reader.getSurface());}
      if(before!=null)worker.post(before::close);
    }
  }
  private void sendFrame(ImageReader source){
    try(Image img=source.acquireLatestImage()){
      if(img==null||reader!=source||!running||!visible)return;
      long now=SystemClock.elapsedRealtime();if(now-last<135)return;last=now;
      Image.Plane plane=img.getPlanes()[0];int stride=plane.getRowStride()/plane.getPixelStride();
      Bitmap raw=Bitmap.createBitmap(stride,img.getHeight(),Bitmap.Config.ARGB_8888);
      raw.copyPixelsFromBuffer(plane.getBuffer());Bitmap trimmed=Bitmap.createBitmap(raw,0,0,img.getWidth(),img.getHeight());
      ByteArrayOutputStream out=new ByteArrayOutputStream();
      trimmed.compress(Bitmap.CompressFormat.JPEG,65,out);
      if(trimmed!=raw)trimmed.recycle();raw.recycle();
      synchronized(gate){if(running&&visible&&source==reader)Core.frame(out.toByteArray());}
    }catch(Exception ignored){if(running)Core.blank();}
  }
  private void end(){
    synchronized(gate){running=false;visible=false;active=false;Core.stop();}
    stopSelf();
  }
  public void onDestroy(){
    synchronized(gate){running=false;visible=false;active=false;Core.stop();}
    ui.removeCallbacksAndMessages(null);
    if(display!=null)display.release();
    if(projection!=null){projection.unregisterCallback(cb);projection.stop();}
    if(reader!=null&&worker!=null){ImageReader old=reader;worker.post(old::close);}
    capture.quitSafely();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
  }
}
