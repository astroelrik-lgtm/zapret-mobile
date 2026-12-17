package local.zapret.mobile;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

final class SettingsPanel {
    private final Main host;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService files=Executors.newSingleThreadExecutor();
    private AlertDialog editor,diagnostics,proxies;
    private ExecutorService checks;
    private int generation;
    private EditText strategies,domains;
    private String pendingExport;
    SettingsPanel(Main host){this.host=host;}
    static Rules read(SharedPreferences prefs){
        return new Rules(prefs.getString("rules",Rules.DEFAULT),prefs.getString("sites",Rules.SITES));
    }
    void close(){
        ui.removeCallbacksAndMessages(null);files.shutdownNow();
        if(proxies!=null)proxies.dismiss();
        if(editor!=null)editor.dismiss();
        if(diagnostics!=null)diagnostics.dismiss();
    }
    private int dp(int d){return host.dp(d);}
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(host);
        l.setOrientation(LinearLayout.VERTICAL);l.setBackgroundColor(Main.BG);
        l.setPadding(dp(18),dp(10),dp(18),dp(8));return l;
    }
    private TextView line(LinearLayout l,String s,int color,int size){
        TextView t=new TextView(host);t.setTextColor(color);t.setTextSize(size);t.setText(s);
        t.setPadding(0,dp(6),0,dp(6));l.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    private TextView button(LinearLayout l,String s){
        TextView t=line(l,s,Main.MINT,16);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setMinHeight(dp(44));return t;
    }
    private AlertDialog show(String title,LinearLayout content,String positive){
        ScrollView scroll=new ScrollView(host);scroll.addView(content);
        AlertDialog.Builder b=new AlertDialog.Builder(host).setTitle(title).setView(scroll)
            .setNegativeButton("Закрыть",null);
        if(positive!=null)b.setPositiveButton(positive,null);
        AlertDialog a=b.create();a.show();
        a.getWindow().setBackgroundDrawable(host.shape(Main.BG));
        a.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        a.getButton(-2).setTextColor(Main.GRAY);
        if(positive!=null)a.getButton(-1).setTextColor(Main.MINT);
        return a;
    }
    private EditText field(LinearLayout l,String value){
        EditText e=new EditText(host);e.setTypeface(Typeface.MONOSPACE);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextSize(13);e.setTextColor(Color.WHITE);e.setText(value);
        e.setGravity(Gravity.TOP);e.setMinLines(4);e.setPadding(dp(12),dp(10),dp(12),dp(10));
        e.setBackground(host.shape(Main.CARD));l.addView(e,new LinearLayout.LayoutParams(-1,-2));
        return e;
    }
    private void notice(String t){Toast.makeText(host,t,Toast.LENGTH_LONG).show();}
    private void openTelegram(String link){
        for(String pkg:new String[]{Apps.TG,"org.telegram.messenger.web"}){
            try{
                host.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(link)).setPackage(pkg));
                return;
            }catch(ActivityNotFoundException|SecurityException ignored){}
        }
        notice("Установите Telegram для Android");
    }
    void telegram(){
        if(proxies!=null&&proxies.isShowing())return;
        LinearLayout l=column();
        line(l,"Добавьте по очереди два сервера и подтвердите каждый в Telegram. В «Данные и память → Настройки прокси» включите автопереключение. Оно работает и без Zapret.",Color.WHITE,15);
        line(l,"Оператор видит IP и время подключения. TCP показывает только доступность порта. Статус подключения смотрите в Telegram.",Main.GRAY,14);
        LinearLayout rows=column();rows.setPadding(0,0,0,0);l.addView(rows);
        TextView status=line(l,"",Main.GRAY,14);
        TextView test=button(l,"Проверить и отсортировать");
        TextView update=button(l,"Найти бесплатные прокси");
        line(l,"Публичные каналы в Telegram",Main.GRAY,14);
        for(String channel:new String[]{"ProxyFreeMTProto","ProxyFree_Ru"})
            button(l,"@"+channel+"    ↗").setOnClickListener(v->openTelegram("tg://resolve?domain="+channel));
        line(l,"Ссылки MTProxy",Color.WHITE,16);
        line(l,"Вставьте ссылки t.me/proxy или tg://proxy с ключом в HEX. До 12 серверов. Список хранится на телефоне отдельно от экспорта.",Main.GRAY,14);
        EditText links=field(l,"");
        links.setHint("https://t.me/proxy?…");
        links.setHintTextColor(Main.GRAY);links.setMinLines(2);links.setMaxLines(5);
        links.setSaveEnabled(false);links.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        links.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        TextView add=button(l,"Добавить и проверить");
        TextView clear=button(l,"Очистить список в Zapret");
        List<TelegramProxy> saved=TelegramProxy.read(host.prefs.getString("telegram-links",""));
        Map<String,Integer> times=new java.util.HashMap<>();
        Runnable render=()->{
            rows.removeAllViews();
            List<TelegramProxy> order=new ArrayList<>(saved);
            order.sort(java.util.Comparator.comparingInt(p->{
                int t=times.getOrDefault(p.address(),-1);return t<0?Integer.MAX_VALUE:t;
            }));
            for(TelegramProxy p:order){
                Integer t=times.get(p.address());
                String label=t==null?"открыть":t<0?"нет ответа":"TCP "+t+" мс";
                button(rows,p.address()+"  ·  "+label+"    ↗").setOnClickListener(v->openTelegram(p.link()));
            }
            test.setEnabled(!saved.isEmpty());test.setAlpha(saved.isEmpty()?.45f:1f);
            clear.setVisibility(saved.isEmpty()?View.GONE:View.VISIBLE);
        };
        Runnable check=()->{
            int id=++generation;
            if(checks!=null)checks.shutdownNow();
            checks=Executors.newFixedThreadPool(3);
            times.clear();render.run();
            status.setText(saved.isEmpty()?"Список пуст":"Проверяем доступность…");
            for(TelegramProxy p:saved)checks.execute(()->{
                int ms=p.check();
                ui.post(()->{
                    if(id!=generation)return;
                    times.put(p.address(),ms);
                    if(times.size()==saved.size()){
                        int ok=0;for(int t:times.values())if(t>=0)ok++;
                        status.setText("Доступно по TCP   "+ok+" из "+saved.size());
                        render.run();
                    }
                });
            });
        };
        Runnable persist=()->{
            host.prefs.edit().putString("telegram-links",TelegramProxy.encode(saved)).apply();
            check.run();
        };
        add.setOnClickListener(v->{
            try{
                if(links.getText().toString().trim().isEmpty()){notice("Вставьте ссылку");return;}
                List<TelegramProxy> list=TelegramProxy.read(TelegramProxy.encode(saved)+links.getText());
                saved.clear();saved.addAll(list);links.setText("");persist.run();
            }catch(IllegalArgumentException ex){notice("Проверьте адрес, порт, ключ HEX и лимит 12 серверов");}
        });
        clear.setOnClickListener(v->new AlertDialog.Builder(host).setMessage("Очистить список в Zapret? Настройки Telegram сохранятся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Очистить",(d,w)->{saved.clear();persist.run();}).show());
        test.setOnClickListener(v->check.run());
        update.setOnClickListener(v->{
            int id=++generation;
            status.setText("Загружаем публикации с t.me…");
            files.execute(()->{
                Map<String,TelegramProxy> found=new LinkedHashMap<>();
                for(boolean source:new boolean[]{false,true}){
                    if(Thread.currentThread().isInterrupted())return;
                    try{for(TelegramProxy p:TelegramProxy.fetch(source))found.put(p.address(),p);}
                    catch(IOException|RuntimeException ignored){}
                }
                ui.post(()->{
                    if(id!=generation)return;
                    if(found.isEmpty()){status.setText("Список не загружен. Откройте канал в Telegram и скопируйте ссылку.");return;}
                    status.setText("Найдено серверов   "+found.size());
                    new AlertDialog.Builder(host).setTitle("Добавить в Zapret и проверить?")
                        .setMessage(String.join("\n",found.keySet())+"\n\nВладельцы публичных серверов не проверены. Существующие записи сохранятся.")
                        .setNegativeButton("Отмена",null).setPositiveButton("Добавить",(d,w)->{
                            if(id!=generation)return;
                            for(TelegramProxy p:saved)found.remove(p.address());
                            for(TelegramProxy p:found.values())if(saved.size()<12)saved.add(p);
                            persist.run();
                        }).show();
                });
            });
        });
        proxies=show("Telegram · MTProxy",l,null);
        proxies.setOnDismissListener(d->{generation++;if(checks!=null)checks.shutdownNow();});
        render.run();status.setText(saved.isEmpty()?"Добавьте сервер или откройте канал ниже":"Нажмите на сервер для перехода в Telegram");
    }
    private Rules validateFields(){
        try{return new Rules(strategies.getText().toString(),domains.getText().toString());}
        catch(IllegalArgumentException ex){
            EditText field=ex.getMessage()!=null&&ex.getMessage().startsWith("Сайты")?domains:strategies;
            field.requestFocus();field.setError(ex.getMessage());notice(ex.getMessage());return null;
        }
    }
    void edit(){
        if(editor!=null&&editor.isShowing())return;
        LinearLayout l=column();Rules r=read(host.prefs);
        line(l,"Свои стратегии",Color.WHITE,17);
        line(l,"Одна строка на стратегию. Доступны -s, -d, -f, -t, -r, а также multisplit и multidisorder с pos=. Строки с # пропускаются.",Main.GRAY,14);
        strategies=field(l,r.text);
        line(l,"Домены и исключения",Color.WHITE,17);
        line(l,"Домен без профиля включает подбор. Первые четыре таких адреса проверяются по HTTPS. Для исключения поставьте ! перед доменом.",Main.GRAY,14);
        domains=field(l,r.sites);
        button(l,"Проверить конфигурацию").setOnClickListener(v->{
            Rules data=validateFields();
            if(data!=null)notice("Стратегий "+data.profiles.size()+" • Доменных правил "+data.hosts.size());
        });
        button(l,"Все стратегии и параметры").setOnClickListener(v->{
            Rules data=validateFields();
            if(data==null)return;
            LinearLayout list=column();
            for(Profiles p:data.profiles){
                line(list,p.name,Main.MINT,16);
                TextView flags=line(list,p.flags,Main.GRAY,13);flags.setTypeface(Typeface.MONOSPACE);flags.setTextIsSelectable(true);
            }
            show("Каталог",list,null);
        });
        button(l,"Импортировать файл").setOnClickListener(v->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            open(i,21);
        });
        button(l,"Экспортировать настройки").setOnClickListener(v->{
            Rules data=validateFields();if(data==null)return;
            pendingExport=data.encode();
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"zapret-rules.txt");
            open(i,22);
        });
        line(l,"Изменения вступят в силу при следующем включении VPN. Импорт заменяет черновик. Сохраните его, чтобы применить.",Main.GRAY,13);
        editor=show("Стратегии и сайты",l,"Сохранить");
        editor.getButton(-1).setOnClickListener(v->{
            Rules data=validateFields();if(data==null)return;
            SharedPreferences.Editor change=host.prefs.edit().putString("rules",data.text).putString("sites",data.sites);
            if(data.find(host.prefs.getString("strategy","Авто"))<0)change.putString("strategy","Авто").putInt("mode",0);
            change.apply();editor.dismiss();host.showScope();
            notice(Tunnel.active?"Сохранено. Перезапустите VPN для применения":"Настройки сохранены");
        });
    }
    private void open(Intent intent,int code){
        try{host.startActivityForResult(intent,code);}
        catch(ActivityNotFoundException e){notice("Android не нашёл приложение для выбора файлов");}
    }
    void result(int request,int result,Intent data){
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        if(!"content".equals(data.getData().getScheme())){notice("Выберите файл через Android");return;}
        final String output=pendingExport;
        files.execute(()->{
            try{
                ContentResolver resolver=host.getContentResolver();
                if(request==22){
                    if(output==null)throw new IOException();
                    try(OutputStream out=resolver.openOutputStream(data.getData(),"wt")){
                        if(out==null)throw new IOException();
                        out.write(output.getBytes("UTF-8"));
                    }
                    ui.post(()->{if(!host.isDestroyed())notice("Настройки экспортированы");});return;
                }
                ByteArrayOutputStream dataBytes=new ByteArrayOutputStream();
                try(InputStream in=resolver.openInputStream(data.getData())){
                    if(in==null)throw new IOException();
                    byte[] b=new byte[4096];int n;
                    while((n=in.read(b))!=-1){
                        if(dataBytes.size()+n>196640)throw new IllegalArgumentException("Слишком большой файл");
                        dataBytes.write(b,0,n);
                    }
                }
                String raw=dataBytes.toString("UTF-8").replace("\uFEFF","");
                if(raw.indexOf('\ufffd')>=0)throw new IllegalArgumentException("Нужен файл UTF-8");
                ui.post(()->{
                    if(host.isDestroyed())return;
                    if(editor==null||!editor.isShowing())edit();
                    try{
                        Rules r=raw.startsWith("[strategies]")?Rules.decode(raw):new Rules(strategies.getText().toString(),raw);
                        strategies.setText(r.text);domains.setText(r.sites);notice("Проверьте черновик и нажмите «Сохранить»");
                    }catch(IllegalArgumentException e){notice(e.getMessage());}
                });
            }catch(Exception e){ui.post(()->{if(!host.isDestroyed())notice(e instanceof IllegalArgumentException?e.getMessage():"Не удалось открыть файл");});}
        });
    }
    void report(){
        AutoPilot p=Tunnel.monitor;
        if(p==null||!Tunnel.active){notice("Сначала включите Zapret");return;}
        LinearLayout l=column();
        line(l,"TCP — время подключения через прокси. HTTPS — весь запрос до ответа. Для Telegram проверяется только сайт. У YouTube отдельно проверяются сайт, API и доступность видеосервера. Скорость видео, звонки и игровой пинг проверяйте в самих приложениях.",Main.GRAY,14);
        TextView status=line(l,"",Color.WHITE,14);
        TextView run=button(l,"Проверить все стратегии");
        run.setOnClickListener(v->{if(p.isBusy())p.stopCheck();else p.runAll();});
        Spinner s=new Spinner(host);
        s.setAdapter(new ArrayAdapter<String>(host,android.R.layout.simple_spinner_dropdown_item,p.labels()));
        l.addView(s,new LinearLayout.LayoutParams(-1,dp(48)));
        TextView results=line(l,"",Main.GRAY,14);
        diagnostics=show("Проверка стратегий",l,null);
        Runnable refresh=new Runnable(){public void run(){
            if(!diagnostics.isShowing())return;
            if(Tunnel.monitor!=p){diagnostics.dismiss();return;}
            status.setText(p.summary());
            run.setText(p.isBusy()?"Остановить проверку":"Проверить все стратегии");
            String detail=p.details(Math.max(0,s.getSelectedItemPosition()));
            if(!detail.contentEquals(results.getText()))results.setText(detail);
            ui.postDelayed(this,500);
        }};
        diagnostics.setOnDismissListener(d->ui.removeCallbacks(refresh));refresh.run();
    }
}
