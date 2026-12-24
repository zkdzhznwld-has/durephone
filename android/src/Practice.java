package org.durephone.mobile;

import android.graphics.*;
import android.view.View;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import org.json.JSONArray;

// Renders only a fictional order, never the owner's display, even in split screen.
final class Practice extends View {
  private final Bitmap page=Bitmap.createBitmap(640,960,Bitmap.Config.ARGB_8888);
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  private int stage=0;
  private long last=0;
  private boolean changed=true;
  Practice(Main c){super(c);setContentDescription("연습 주문 · 상품 검수 대기");}
  private void text(Canvas c, String msg, int y,int size,int color){
    p.setColor(color);p.setTextSize(size);p.setFakeBoldText(true);c.drawText(msg,54,y,p);
  }
  private void paint(){
    Canvas c=new Canvas(page);
    c.drawColor(0xfff6f5ff);text(c,"DUREPHONE    /    연습용 주문",90,27,0xff5140b9);
    text(c,"샘플 상품  012",190,53,0xff242342);
    p.setColor(0xffe1defd);c.drawRoundRect(52,235,588,478,32,32,p);
    p.setColor(0xffe4a46c);c.drawRoundRect(219,283,421,431,12,12,p);
    p.setColor(0xffffe2ad);c.drawRect(296,283,344,431,p);
    text(c,stage>0?"✓   상품 검수 완료":"○   상품 검수 대기",574,36,stage>0?0xff13634d:0xff393752);
    text(c,stage>1?"✓   포장 확인 완료":"○   포장 확인 대기",655,36,stage>1?0xff13634d:0xff393752);
    p.setColor(0xff5140b9);c.drawRoundRect(52,740,588,867,25,25,p);
    p.setTextAlign(Paint.Align.CENTER);p.setTextSize(40);p.setColor(Color.WHITE);
    c.drawText(new String[]{"검수 완료","포장 완료","다시 연습"}[stage],320,817,p);
    p.setTextAlign(Paint.Align.LEFT);
  }
  @Override protected void onDraw(Canvas c){paint();c.drawBitmap(page,null,new Rect(0,0,getWidth(),getHeight()),p);}
  void step(){
    if(!isShown()||!hasWindowFocus()){Core.blank();return;}
    long now=SystemClock.elapsedRealtime();
    String event=Core.input();
    if(!event.isEmpty())try{
      JSONArray a=new JSONArray(event);int x=a.getInt(0),y=a.getInt(1);
      if(x>=813&&x<=9187&&y>=7709&&y<=9031){
        stage=(stage+1)%3;changed=true;invalidate();
        setContentDescription(new String[]{"연습 주문 · 상품 검수 대기","연습 주문 · 상품 검수 완료","연습 주문 · 포장 확인 완료"}[stage]);
      }
    }catch(Exception ignored){}
    if(changed||now-last>650){
      paint();ByteArrayOutputStream out=new ByteArrayOutputStream();
      page.compress(Bitmap.CompressFormat.JPEG,83,out);Core.frame(out.toByteArray());
      changed=false;last=now;
    }
  }
}
