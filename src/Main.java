package local.zapret.mobile;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.VpnService;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
 static final int MINT=0xff67f2bf,BG=0xff101622,CARD=0xff1d2636,GRAY=0xffb3c2d6;
 LinearLayout body;
 SharedPreferences prefs;
 TextView status,action,mode,detail;
 List<View> settings=new ArrayList<>();
 Handler handler=new Handler(Looper.getMainLooper());
 int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 GradientDrawable shape(int color){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(18));return d;
 }
 <T extends View>T put(T v,int gap){
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);body.addView(v,lp);return v;
 }
 TextView line(String s,int size,int color,int gap){
  TextView v=put(new TextView(this),gap);v.setTextSize(size);v.setTextColor(color);v.setText(s);return v;
 }
 void toggle(String key,String label,boolean def){
  Switch s=put(new Switch(this),6);s.setText(label);s.setTextSize(17);s.setTextColor(Color.WHITE);
  s.setPadding(dp(18),dp(15),dp(18),dp(15));s.setBackground(shape(CARD));
  s.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{MINT,GRAY}));
  s.setChecked(prefs.getBoolean(key,def));
  s.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());
  if(!key.equals("boot"))settings.add(s);
 }
 void select(int n){
  n=Profiles.valid(n);
  prefs.edit().putInt("mode",n).apply();
  mode.setText(Profiles.ALL[n].name+"    ⌄");
  detail.setText(Profiles.ALL[n].description);
 }
 public void onCreate(Bundle b){
  super.onCreate(b);prefs=getSharedPreferences("prefs",0);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
  body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
  body.setPadding(dp(22),dp(35),dp(22),dp(38));
  scroll.setOnApplyWindowInsetsListener((v,in)->{v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());return in;});
  setContentView(scroll);
  line("Z   /   MOBILE     •     0.5.1",13,MINT,0).setTypeface(Typeface.DEFAULT_BOLD);
  line("Zapret",38,Color.WHITE,10).setTypeface(Typeface.DEFAULT_BOLD);
  status=line("",15,GRAY,5);
  action=line("",20,BG,22);action.setGravity(Gravity.CENTER);action.setMinHeight(dp(70));action.setTypeface(Typeface.DEFAULT_BOLD);
  action.setOnClickListener(v->{
   if(Tunnel.active){
    startService(new Intent(this,Tunnel.class).setAction(Tunnel.STOP));
    return;
   }
   if(Apps.selected(prefs).isEmpty()){Tunnel.status="Выберите хотя бы одно приложение";return;}
   Intent request=VpnService.prepare(this);
   if(request!=null)startActivityForResult(request,7);else connect();
  });
  line("ПРИЛОЖЕНИЯ",12,MINT,26);
  toggle(Apps.YT,"YouTube",true);
  toggle(Apps.DC,"Discord",true);
  TextView extra=line("",16,MINT,8);
  extra.setPadding(dp(18),dp(16),dp(18),dp(16));extra.setBackground(shape(CARD));
  Runnable updateCount=()->extra.setText("Другие приложения  •  "+prefs.getStringSet("extra",Collections.emptySet()).size()+"    ›");
  updateCount.run();settings.add(extra);
  extra.setOnClickListener(v->Apps.choose(this,prefs,updateCount));
  line("ПРОФИЛЬ ПОДКЛЮЧЕНИЯ",12,MINT,24);
  mode=line("",18,Color.WHITE,8);mode.setBackground(shape(CARD));mode.setPadding(dp(18),dp(16),dp(18),dp(16));settings.add(mode);
  detail=line("",14,GRAY,9);select(prefs.getInt("mode",0));
  mode.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Профиль подключения").setSingleChoiceItems(Profiles.names(),prefs.getInt("mode",0),(d,i)->{select(i);d.dismiss();}).show());
  toggle("boot","Запуск после перезагрузки",false);
  line("Настройки можно менять при отключённом VPN. Включение заменит другой VPN. Обработка на телефоне, DNS — Cloudflare (1.1.1.1).",14,GRAY,18);
  line("GPLv3  •  ByeDPI  /  hev-socks5-tunnel",12,GRAY,16);
 }
 void connect(){
  try{startForegroundService(new Intent(this,Tunnel.class));}
  catch(RuntimeException e){Tunnel.status="Android запретил запуск службы";}
 }
 protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==7){if(result==RESULT_OK)connect();else Tunnel.status="Нет разрешения VPN";}
 }
 Runnable refresh=new Runnable(){public void run(){
  boolean on=Tunnel.active;
  status.setText(Tunnel.status);status.setTextColor(on?MINT:GRAY);
  if(!Boolean.valueOf(on).equals(action.getTag())){
   action.setTag(on);action.setText(on?"Отключить":"Включить");action.setBackground(shape(on?0xffffad9f:MINT));
   for(View v:settings){v.setEnabled(!on);v.setAlpha(on?.58f:1f);}
  }
  handler.postDelayed(this,450);
 }};
 protected void onResume(){super.onResume();refresh.run();}
 protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}



