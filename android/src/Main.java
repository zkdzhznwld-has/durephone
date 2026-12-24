package org.durephone.mobile;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.media.projection.*;
import android.provider.Settings;
import java.net.*;
import java.util.*;
import org.json.*;

public final class Main extends Activity {
  private final Handler timer=new Handler(Looper.getMainLooper());
  private LinearLayout layout,people;
  private EditText team;
  private TextView status;
  private Button reveal;
  private String invite="",last="",target="";
  private Practice board;
  private boolean foreground=false,visibleKey=false;
  private static final int PURPLE=0xff5140b9,INK=0xff23233e,GRAY=0xff575772;
  private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
  private void notice(String m){Toast.makeText(this,m,Toast.LENGTH_SHORT).show();}
  private <T extends View> T add(LinearLayout l,T v,int top){
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);l.addView(v,p);return v;
  }
  private TextView label(LinearLayout l,String s,int size,int color,int gap){
    TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
    if(size>=18)t.setTypeface(Typeface.DEFAULT_BOLD);t.setLineSpacing(dp(3),1);return add(l,t,gap);
  }
  private Button btn(LinearLayout l,String s,boolean major,Runnable f){
    Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(16);b.setTextColor(major?Color.WHITE:PURPLE);
    GradientDrawable d=new GradientDrawable();d.setColor(major?PURPLE:0xffeeebff);d.setCornerRadius(dp(12));
    b.setBackground(d);b.setOnClickListener(v->f.run());return add(l,b,10);
  }
  protected void onCreate(Bundle saved){
    super.onCreate(saved);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(Color.WHITE);
    layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(dp(22),dp(36),dp(22),dp(46));sc.addView(layout);
    sc.setOnApplyWindowInsetsListener((v,i)->{
      android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars());
      v.setPadding(b.left,b.top,b.right,b.bottom);return i;
    });
    setContentView(sc);home();
  }
  private void home(){
    invite="";last="";target="";visibleKey=false;people=null;board=null;layout.removeAllViews();
    label(layout,"DUREPHONE    /    두레폰",17,PURPLE,0);
    label(layout,"한 대의 업무폰을\n팀과 함께 쓰세요",30,INK,20);
    label(layout,"같은 와이파이에서 최대 세 명이 참여합니다. 초대를 받아도 이 기기에서 승인해야 볼 수 있습니다.",16,GRAY,13);
    label(layout,"팀 이름",16,INK,28);team=add(layout,new EditText(this),4);
    team.setHint("예) 출고팀");team.setText("연습팀");team.setSingleLine(true);team.setTextSize(19);
    btn(layout,"새 팀 열기",true,this::create);
    label(layout,"처음이라면",19,INK,34);
    label(layout,"1   PC에서 두레폰을 실행합니다.\n2   이 기기의 초대 내용을 비공개로 전달합니다.\n3   이름과 번호를 확인하고 권한을 선택합니다.\n4   연습 주문으로 먼저 연결을 확인합니다.",16,GRAY,10);
    label(layout,"팀을 닫으면 참여 권한과 초대가 사라집니다. 공유 도중에도 화면 잠금으로 종료할 수 있습니다.",14,GRAY,22);
  }
  private static String address()throws Exception{
    for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces())){
      if(!n.isUp()||!n.getName().startsWith("wlan"))continue;
      for(InetAddress a:Collections.list(n.getInetAddresses()))
        if(a instanceof Inet4Address&&a.isSiteLocalAddress())return a.getHostAddress();
    }
    return "";
  }
  private void create(){
    String title=team.getText().toString().trim();
    if(!title.matches("[\\p{L}\\p{N} ._-]{1,22}")){notice("팀 이름은 글자와 숫자 등 22자 이내로 정해 주세요.");return;}
    String ip;
    try{ip=address();}catch(Exception e){ip="";}
    if(ip.isEmpty()){notice("사설 IPv4 주소가 있는 와이파이에 연결하세요.");return;}
    try{invite=Core.open(ip,title);}catch(Throwable t){invite="";}
    if(invite==null||invite.isEmpty()){notice("팀을 열지 못했습니다. 연결을 확인하세요.");return;}
    getSystemService(InputMethodManager.class).hideSoftInputFromWindow(team.getWindowToken(),0);
    layout.removeAllViews();label(layout,title,26,INK,0);
    label(layout,"초대 내용을 비공개로 전달하고 PC와 확인 번호를 대조하세요. 초대 키를 가진 사람은 팀 참여를 요청할 수 있습니다.",15,GRAY,8);
    reveal=btn(layout,"초대 내용 보기",false,()->{visibleKey=!visibleKey;reveal.setText(visibleKey?invite:"초대 내용 보기");});
    btn(layout,"초대 복사",false,()->{
      ClipData d=ClipData.newPlainText("두레폰 초대",invite);
      PersistableBundle b=new PersistableBundle();b.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);d.getDescription().setExtras(b);
      getSystemService(ClipboardManager.class).setPrimaryClip(d);notice("초대 내용을 복사했습니다.");
    });
    label(layout,"참여 요청과 권한",19,INK,18);
    people=add(layout,new LinearLayout(this),0);people.setOrientation(LinearLayout.VERTICAL);
    status=label(layout,"아직 화면을 공유하지 않습니다.",15,GRAY,12);
    btn(layout,"연습 주문 열기",true,this::practice);
    btn(layout,"다른 앱 공유 설정",false,this::choose);
    btn(layout,"팀 닫기 · 모두 내보내기",false,this::closeTeam);
    updateMembers();
  }
  private void updateMembers(){
    String data=Core.members();if(data==null||data.isEmpty()){home();return;}
    if(Cast.active)status.setText("업무 앱 공유 중 · 알림에서 종료하세요.");
    else status.setText("공유할 화면을 선택하세요.");
    if(data.equals(last))return;
    last=data;people.removeAllViews();
    try{
      JSONObject all=new JSONObject(data);JSONArray list=all.getJSONArray("people");
      if(list.length()==0)label(people,"PC에서 참여를 요청하면 여기에 표시됩니다.",15,GRAY,6);
      for(int i=0;i<list.length();i++){
        JSONObject item=list.getJSONObject(i);int id=item.getInt("id"),role=item.getInt("role");String name=item.getString("name");
        String mode=all.optInt("driver")==id?"조작 중":new String[]{"승인 대기","보기 전용","보기 · 조작"}[role];
        btn(people,name+"  ·  "+id+"  ·  "+mode,false,()->{
          new AlertDialog.Builder(this).setTitle(name+" · "+id).setItems(new String[]{"보기만 허용","보기와 조작 허용","거절 또는 권한 회수"},(d,which)->{
            Core.permit(id,which==2?0:which+1);updateMembers();
          }).setNegativeButton("취소",null).show();
        });
      }
    }catch(JSONException e){closeTeam();}
  }
  private void practice(){
    if(Cast.active){notice("현재 공유를 먼저 종료하세요.");return;}
    final Dialog d=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
    LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(28),dp(58),dp(28),dp(50));
    label(l,"연습용 주문만 공유 중",22,INK,8);
    label(l,"PC에서 조작을 시작한 뒤 아래 주문의 버튼을 눌러 보세요. 다른 앱은 보이지 않습니다.",15,GRAY,8);
    board=new Practice(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,0,1);p.topMargin=dp(15);l.addView(board,p);
    btn(l,"연습 종료 · 팀 관리로",true,d::dismiss);
    d.setContentView(l);d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    d.setOnDismissListener(x->{board=null;Core.blank();});d.show();
  }
  private void choose(){
    if(Cast.active){notice("현재 공유를 먼저 종료하세요.");return;}
    if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){
       requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},30);
       notice("공유 중 알림을 허용한 뒤 다시 선택하세요.");return;
    }
    new AlertDialog.Builder(this).setTitle("업무 앱 한 개만 공유하세요")
      .setMessage("승인한 모든 팀원이 화면을 봅니다. 안드로이드 창에서 한 개의 앱만 선택하세요. 개인 앱, 인증, 결제, 잠금 화면은 사용하지 마세요. 휴대폰 알림에서 공유를 끝낼 수 있습니다.")
      .setPositiveButton("보기만", (d,w)->{target="";capture();})
      .setNeutralButton("터치 허용 설정",(d,w)->selectTarget())
      .setNegativeButton("취소",null).show();
  }
  private void selectTarget(){
    if(Point.instance==null){
      new AlertDialog.Builder(this).setTitle("터치 권한 안내")
        .setMessage("두레폰 접근성 서비스는 앞에 열린 앱을 확인하고 팀원이 보낸 터치와 밀기를 실행합니다. 화면 내용을 볼 수 있는 강한 권한입니다. 필요할 때만 직접 켜고 끝나면 꺼 주세요. 설정하고 돌아와 다시 선택하세요.")
        .setPositiveButton("설정 열기",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).setNegativeButton("취소",null).show();return;
    }
    ArrayList<String> names=new ArrayList<>(),packages=new ArrayList<>();
    PackageManager pm=getPackageManager();
    Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for(ResolveInfo a:pm.queryIntentActivities(query,0)){
      String id=a.activityInfo.packageName;
      if(id.equals(getPackageName())||packages.contains(id)||(a.activityInfo.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)!=0)continue;
      packages.add(id);names.add(a.loadLabel(pm)+" · "+id);
    }
    if(names.isEmpty()){notice("선택 가능한 비시스템 앱이 없습니다.");return;}
    new AlertDialog.Builder(this).setTitle("직접 설치한 업무 앱 선택")
      .setItems(names.toArray(new String[0]),(d,i)->{
        target=packages.get(i);
        new AlertDialog.Builder(this).setTitle("같은 앱을 다시 선택하세요")
        .setMessage(names.get(i)+"\n\n안드로이드 공유 창에서 위 앱 한 개를 선택하세요. 다른 앱을 고르면 화면과 조작이 어긋날 수 있습니다.")
        .setPositiveButton("공유 승인 화면 열기",(a,w)->capture()).setNegativeButton("취소",null).show();
      }).setNegativeButton("취소",null).show();
  }
  private void capture(){startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),72);}
  @Override protected void onActivityResult(int req,int result,Intent data){
    super.onActivityResult(req,result,data);
    if(req==72&&result==RESULT_OK&&data!=null&&!invite.isEmpty())
      startForegroundService(new Intent(this,Cast.class).putExtra("approval",data).putExtra("target",target));
  }
  private final Runnable run=new Runnable(){
    public void run(){
      if(!foreground)return;
      if(board!=null)board.step();else if(people!=null)updateMembers();
      timer.postDelayed(this,board==null?450:60);
    }
  };
  private void closeTeam(){
    stopService(new Intent(this,Cast.class));Core.stop();if(!isFinishing())home();
  }
  private final BroadcastReceiver lock=new BroadcastReceiver(){
    public void onReceive(Context c,Intent i){if(!invite.isEmpty()){Core.stop();stopService(new Intent(c,Cast.class));finish();}}
  };
  @Override protected void onStart(){super.onStart();if(!listening){registerReceiver(lock,new IntentFilter(Intent.ACTION_SCREEN_OFF),RECEIVER_NOT_EXPORTED);listening=true;}}
  private boolean listening;
  @Override protected void onResume(){super.onResume();foreground=true;timer.post(run);}
  @Override protected void onPause(){foreground=false;timer.removeCallbacks(run);if(board!=null)Core.blank();super.onPause();}
  @Override protected void onDestroy(){if(listening)unregisterReceiver(lock);if(!invite.isEmpty()){Core.stop();stopService(new Intent(this,Cast.class));}super.onDestroy();}
  @Override public void onBackPressed(){if(!invite.isEmpty())closeTeam();else finish();}
}
