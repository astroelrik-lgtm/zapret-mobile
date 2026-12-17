package local.zapret.mobile;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
    static final int MINT=0xff67f2bf,BG=0xff101622,CARD=0xff1d2636,GRAY=0xffb3c2d6;
    private LinearLayout body,icons;
    private FrameLayout root;
    private Reveal.Badge badge;
    private Apps apps;
    private SettingsPanel panel;
    private TextView report,inspect,config;
    SharedPreferences prefs;
    private TextView status,action,mode,detail,edit,scope,automatic,manual,profileTitle;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final List<View> settings=new ArrayList<>();
    private boolean pending;
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color){return rounded(color,18);}
    private GradientDrawable rounded(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private <T extends View>T put(LinearLayout parent,T v,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(gap);parent.addView(v,lp);return v;
    }
    private TextView label(String s,int size,int color){
        TextView v=new TextView(this);
        v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;
    }
    private TextView line(String s,int size,int color,int gap){
        return put(body,label(s,size,color),gap);
    }
    private TextView tab(LinearLayout row,String title,boolean auto){
        TextView button=label(title,15,Color.WHITE);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinHeight(dp(46));
        button.setPadding(dp(4),dp(8),dp(4),dp(8));
        row.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        settings.add(button);
        button.setOnClickListener(v->{
            if(Tunnel.active || pending || auto==Apps.all(prefs))return;
            prefs.edit().putBoolean("allApps",auto).apply();
            showScope();
        });
        return button;
    }
    private void styleTab(TextView tab,boolean selected){
        tab.setSelected(selected);
        tab.setBackground(rounded(selected?0xff2e4650:Color.TRANSPARENT,13));
        tab.setTextColor(selected?MINT:GRAY);
    }
    void showScope(){
        boolean all=Apps.all(prefs);
        styleTab(automatic,all);styleTab(manual,!all);
        Collection<String> ids=all?Apps.EXAMPLES:Apps.selected(prefs);
        scope.setText(all?"Все приложения":"Выбрано приложений • "+ids.size());
        icons.removeAllViews();
        for(String id:ids){
            ImageView image=new ImageView(this);
            image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(37),dp(37));
            lp.rightMargin=dp(10);
            icons.addView(image,lp);
            apps.bind(image,id,true);
        }
        if(all){
            View more=new View(this){
                final Paint dots=new Paint(Paint.ANTI_ALIAS_FLAG);
                protected void onDraw(Canvas canvas){
                    dots.setColor(GRAY);
                    for(int i=-1;i<=1;i++)canvas.drawCircle(getWidth()*.5f+i*dp(7),getHeight()*.5f,dp(2),dots);
                }
            };
            more.setBackground(rounded(0xff303d51,19));
            icons.addView(more,new LinearLayout.LayoutParams(dp(37),dp(37)));
        }
        edit.setVisibility(all?View.GONE:View.VISIBLE);
        mode.setVisibility(all?View.GONE:View.VISIBLE);
        profileTitle.setVisibility(all?View.GONE:View.VISIBLE);
        if(all){
            detail.setText("Zapret проверит доступность сервисов и подберёт стратегию для каждого. Выбирать приложения не нужно.");
        }else {
            int n=SettingsPanel.read(prefs).find(prefs.getString("strategy",""));
            select(n<0?Profiles.fromOldMode(prefs.getInt("mode",0)):n);
        }
    }
    private void select(int n){
        Rules r=SettingsPanel.read(prefs);
        if(n<0||n>=r.profiles.size())n=0;
        Profiles p=r.profiles.get(n);
        prefs.edit().putInt("mode",0).putString("strategy",p.name).apply();
        mode.setText(p.name+"    ⌄");
        detail.setText(p.description);
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("prefs",0);
        apps=new Apps(this);
        panel=new SettingsPanel(this);
        root=new FrameLayout(this);
        root.setBackgroundColor(BG);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        body.setPadding(dp(22),dp(24),dp(22),dp(28));
        scroll.setOnApplyWindowInsetsListener((v,in)->{
            v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),
                in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());return in;
        });
        setContentView(root);
        LinearLayout header=put(body,new LinearLayout(this),0);
        header.setGravity(Gravity.CENTER_VERTICAL);
        badge=new Reveal.Badge(this);
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        header.addView(badge,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView name=label("Zapret",32,Color.WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);name.setPadding(dp(10),0,0,0);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label("0.8.0",13,MINT);
        version.setPadding(dp(10),dp(5),dp(10),dp(5));version.setBackground(rounded(0xff1c3339,10));
        header.addView(version);
        status=line("",15,GRAY,18);
        action=line("",20,BG,14);
        action.setGravity(Gravity.CENTER);action.setMinHeight(dp(66));
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setOnClickListener(v->{
            if(pending)return;
            if(Tunnel.active){
                startService(new Intent(this,Tunnel.class).setAction(Tunnel.STOP));return;
            }
            if(!Apps.all(prefs) && Apps.selected(prefs).isEmpty()){
                Tunnel.status="Выберите хотя бы одно приложение";return;
            }
            Intent request=VpnService.prepare(this);
            if(request!=null){pending=true;startActivityForResult(request,7);}else connect();
        });
        line("РЕЖИМ",12,MINT,25).setLetterSpacing(.1f);
        LinearLayout tabs=put(body,new LinearLayout(this),9);
        tabs.setBackground(shape(CARD));
        tabs.setPadding(dp(4),dp(4),dp(4),dp(4));
        automatic=tab(tabs,"Автоматически",true);
        manual=tab(tabs,"Вручную",false);
        LinearLayout card=put(body,new LinearLayout(this),12);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(16),dp(16),dp(16));card.setBackground(shape(CARD));
        scope=put(card,label("",17,Color.WHITE),0);
        scope.setTypeface(Typeface.DEFAULT_BOLD);
        HorizontalScrollView tray=put(card,new HorizontalScrollView(this),13);
        tray.setHorizontalScrollBarEnabled(false);
        icons=new LinearLayout(this);
        tray.addView(icons);
        edit=put(card,label("Выбрать приложения    ›",16,MINT),6);
        edit.setMinHeight(dp(44));edit.setGravity(Gravity.CENTER_VERTICAL);
        edit.setOnClickListener(v->apps.choose());settings.add(edit);
        profileTitle=line("ПРОФИЛЬ",12,MINT,20);profileTitle.setLetterSpacing(.1f);
        mode=line("",17,Color.WHITE,8);
        mode.setBackground(shape(CARD));mode.setPadding(dp(16),dp(14),dp(16),dp(14));
        settings.add(mode);
        mode.setOnClickListener(v->{
            Rules r=SettingsPanel.read(prefs);
            new AlertDialog.Builder(this).setTitle("Стратегии • "+r.profiles.size())
                .setSingleChoiceItems(r.names(),r.find(prefs.getString("strategy","Авто")),
                    (d,i)->{if(!Tunnel.active)select(i);d.dismiss();}).show();
        });
        detail=line("",14,GRAY,12);
        detail.setLineSpacing(dp(2),1);
        showScope();
        TextView telegram=line("Telegram  ·  Прокси    ›",16,MINT,12);
        telegram.setBackground(shape(CARD));
        telegram.setPadding(dp(16),dp(14),dp(16),dp(14));
        telegram.setOnClickListener(v->panel.telegram());
        line("ДИАГНОСТИКА",12,MINT,20).setLetterSpacing(.1f);
        report=line("",14,Color.WHITE,9);
        report.setBackground(shape(CARD));
        report.setPadding(dp(16),dp(13),dp(16),dp(13));
        report.setLineSpacing(dp(2),1);
        inspect=line("Проверить стратегии    ›",16,MINT,8);
        inspect.setMinHeight(dp(44));inspect.setGravity(Gravity.CENTER_VERTICAL);
        inspect.setOnClickListener(v->panel.report());
        config=line("Стратегии и сайты    ›",16,Color.WHITE,4);
        config.setBackground(shape(CARD));config.setPadding(dp(16),dp(14),dp(16),dp(14));
        config.setOnClickListener(v->panel.edit());
        Switch boot=put(body,new Switch(this),20);
        boot.setText("Запуск после перезагрузки");boot.setTextSize(15);boot.setTextColor(Color.WHITE);
        boot.setPadding(dp(16),dp(14),dp(16),dp(14));boot.setBackground(shape(CARD));
        boot.setThumbTintList(new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_checked},{}},new int[]{MINT,GRAY}));
        boot.setChecked(prefs.getBoolean("boot",false));
        boot.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("boot",on).apply());
        line("Для смены режима отключите VPN. Zapret заменяет другой VPN и обрабатывает трафик на телефоне. DNS — Cloudflare через HTTPS.",13,GRAY,18);
        line("GPLv3  •  ByeDPI  /  hev-socks5-tunnel",12,0xff8a9cb5,14);
        if(b!=null)pending=b.getBoolean("pending");
    }
    protected void onSaveInstanceState(Bundle out){
        out.putBoolean("pending",pending);
        super.onSaveInstanceState(out);
    }
    protected void onStart(){
        super.onStart();
        if(!pending)Reveal.play(root,badge);
    }
    protected void onStop(){
        Reveal.finish(root);
        super.onStop();
    }
    private void connect(){
        try{startForegroundService(new Intent(this,Tunnel.class));}
        catch(RuntimeException e){Tunnel.status="Android запретил запуск службы";}
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==21||request==22){panel.result(request,result,data);return;}
        if(request==7){pending=false;if(result==RESULT_OK)connect();else Tunnel.status="Нет разрешения VPN";}
    }
    private final Runnable refresh=new Runnable(){public void run(){
        boolean on=Tunnel.active;
        AutoPilot current=Tunnel.monitor;
        String s=current==null?"После включения Zapret проверит YouTube, Telegram, Discord и X через HTTPS.":current.summary();
        if(!s.contentEquals(report.getText()))report.setText(s);
        if(!Tunnel.status.contentEquals(status.getText()))status.setText(Tunnel.status);
        status.setTextColor(on?MINT:GRAY);
        if(!Boolean.valueOf(on).equals(action.getTag())){
            action.setTag(on);action.setText(on?"Отключить":"Включить");
            action.setBackground(shape(on?0xffffad9f:MINT));
            for(View v:settings){v.setEnabled(!on);v.setAlpha(on&&!v.isSelected()?.6f:1f);}
        }
        handler.postDelayed(this,current!=null&&current.isBusy()?500:1000);
    }};
    protected void onResume(){super.onResume();refresh.run();}
    protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
    protected void onDestroy(){panel.close();apps.close();super.onDestroy();}
}
