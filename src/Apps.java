package local.zapret.mobile;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.util.LruCache;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

final class Apps {
    static final String YT="com.google.android.youtube", DC="com.discord",
        TG="org.telegram.messenger", X="com.twitter.android";
    static final List<String> EXAMPLES=Arrays.asList(YT,DC,TG,"org.telegram.messenger.web",X);

    static boolean all(SharedPreferences prefs) {
        return prefs.getBoolean("allApps",true);
    }
    static Set<String> selected(SharedPreferences prefs) {
        Set<String> result=new LinkedHashSet<>();
        if (prefs.getBoolean(YT,true)) result.add(YT);
        if (prefs.getBoolean(DC,true)) result.add(DC);
        result.addAll(new TreeSet<>(prefs.getStringSet("extra",Collections.emptySet())));
        return result;
    }

    private final Main host;
    private final PackageManager pm;
    private final ExecutorService loader=Executors.newSingleThreadExecutor();
    private final LruCache<String,Bitmap> images=new LruCache<>(48);

    Apps(Main host) {
        this.host=host;
        pm=host.getPackageManager();
    }
    void close() {
        loader.shutdownNow();
        images.evictAll();
    }
    private int dp(int value) {return host.dp(value);}
    private Bitmap load(String id) {
        try {
            Drawable d=pm.getApplicationIcon(id);
            int size=dp(44);
            Bitmap icon=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            d.setBounds(0,0,size,size);
            d.draw(new Canvas(icon));
            // Some launchers include a wide transparent margin in every icon.
            int margin=size/6;
            int[] pixels=new int[size*size];
            icon.getPixels(pixels,0,size,0,0,size,size);
            for(int y=0;y<size && margin>0;y++)for(int x=0;x<size;x++){
                if(Color.alpha(pixels[y*size+x])>48)
                    margin=Math.min(margin,Math.min(Math.min(x,y),size-1-Math.max(x,y)));
            }
            int edge=size-2*margin;
            Bitmap result=Bitmap.createBitmap(edge,edge,Bitmap.Config.ARGB_8888);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new BitmapShader(icon,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP));
            Canvas canvas=new Canvas(result);
            canvas.translate(-margin,-margin);
            canvas.drawRoundRect(margin,margin,margin+edge,margin+edge,edge*.26f,edge*.26f,p);
            return result;
        } catch (PackageManager.NameNotFoundException|RuntimeException unavailable) {
            return null;
        }
    }
    void bind(ImageView v,String id,boolean animate) {
        v.setTag(id);
        v.animate().cancel();
        v.setImageDrawable(null);
        v.setVisibility(View.VISIBLE);
        v.setAlpha(1f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        Bitmap prior=images.get(id);
        if(prior!=null) {
            v.setImageBitmap(prior);
            if(animate) pop(v);
            return;
        }
        if(loader.isShutdown())return;
        loader.execute(()->{
            Bitmap bitmap=images.get(id);
            if(bitmap==null) bitmap=load(id);
            final Bitmap image=bitmap;
            if(image!=null) images.put(id,image);
            host.runOnUiThread(()->{
                if(host.isDestroyed() || !id.equals(v.getTag())) return;
                if(image==null){v.setVisibility(View.GONE);return;}
                v.setImageBitmap(image);
                if(animate)pop(v);
            });
        });
    }
    private void pop(ImageView icon) {
        if(icon==null || !android.animation.ValueAnimator.areAnimatorsEnabled())return;
        icon.setScaleX(.55f);icon.setScaleY(.55f);icon.setAlpha(.2f);
        icon.animate().alpha(1).scaleX(1).scaleY(1).setDuration(270)
            .setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    void choose() {
        final SharedPreferences prefs=host.prefs;
        final Set<String> chosen=selected(prefs);
        LinearLayout panel=new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Main.BG);
        panel.setPadding(dp(12),dp(10),dp(12),0);
        EditText search=new EditText(host);
        search.setSingleLine(true);
        search.setHint("Поиск по названию");
        search.setHintTextColor(Main.GRAY);
        search.setTextColor(Color.WHITE);
        search.setTextSize(16);
        panel.addView(search,new LinearLayout.LayoutParams(-1,dp(54)));
        ListView list=new ListView(host);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0,dp(6),0,dp(6));
        panel.addView(list,new LinearLayout.LayoutParams(-1,Math.min(dp(420),host.getResources().getDisplayMetrics().heightPixels/2)));
        AlertDialog dialog=new AlertDialog.Builder(host)
            .setTitle("Приложения")
            .setView(panel).setNegativeButton("Отмена",null)
            .setPositiveButton("Сохранить",(d,i)->{
                if(Tunnel.active)return;
                Set<String> extra=new HashSet<>(chosen);
                boolean yt=extra.remove(YT), dc=extra.remove(DC);
                prefs.edit().putBoolean(YT,yt).putBoolean(DC,dc).putStringSet("extra",extra).apply();
                host.showScope();
            }).create();
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(host.shape(Main.BG));
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.getButton(-1).setTextColor(Main.MINT);
        dialog.getButton(-2).setTextColor(Main.GRAY);
        dialog.getButton(-1).setEnabled(false);
        final Map<String,String> labels=new HashMap<>();
        final List<String> ids=new ArrayList<>(), shown=new ArrayList<>();
        class Rows extends BaseAdapter {
            public int getCount(){return shown.size();}
            public String getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent) {
                LinearLayout row=(LinearLayout)recycled;
                if(row==null) {
                    row=new LinearLayout(host);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(10),dp(10),dp(8),dp(10));
                    row.addView(new ImageView(host),new LinearLayout.LayoutParams(dp(36),dp(36)));
                    TextView text=new TextView(host);
                    text.setPadding(dp(12),0,dp(6),0);
                    text.setTextColor(Color.WHITE);
                    text.setTextSize(15);
                    text.setMaxLines(2);
                    text.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
                    CheckBox box=new CheckBox(host);
                    box.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{Main.MINT,Main.GRAY}));
                    box.setClickable(false);
                    box.setFocusable(false);
                    row.addView(box);
                }
                String id=getItem(i);
                ImageView icon=(ImageView)row.getChildAt(0);
                if(!id.equals(icon.getTag()))bind(icon,id,false);
                ((TextView)row.getChildAt(1)).setText(labels.get(id));
                ((CheckBox)row.getChildAt(2)).setChecked(chosen.contains(id));
                row.setBackground(chosen.contains(id)?host.shape(Main.CARD):null);
                return row;
            }
            void filter(){
                String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for(String id:ids) if(labels.get(id).toLowerCase(Locale.ROOT).contains(query)
                    ||id.toLowerCase(Locale.ROOT).contains(query))shown.add(id);
                notifyDataSetChanged();
                list.setSelection(0);
            }
            void count(){
                dialog.setTitle("Выбрано приложений • "+chosen.size());
                dialog.getButton(-1).setEnabled(!chosen.isEmpty());
            }
        }
        Rows rows=new Rows();
        list.setAdapter(rows);
        list.setOnItemClickListener((parent,row,i,key)->{
            String id=rows.getItem(i);
            if(!chosen.remove(id)){
                chosen.add(id);
                pop((ImageView)row.findViewWithTag(id));
            }
            rows.notifyDataSetChanged();
            rows.count();
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(Editable e){rows.filter();}
        });
        loader.execute(()->{
            Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            Map<String,String> found=new HashMap<>();
            for(ResolveInfo item:pm.queryIntentActivities(launcher,0)){
                if(Thread.currentThread().isInterrupted())return;
                String id=item.activityInfo.packageName;
                if(id.equals(host.getPackageName()))continue;
                found.put(id,item.loadLabel(pm).toString().replace('\n',' ').trim());
            }
            host.runOnUiThread(()->{
                if(!dialog.isShowing() || host.isDestroyed())return;
                chosen.retainAll(found.keySet());
                labels.putAll(found);
                ids.addAll(labels.keySet());
                ids.sort(Comparator.comparingInt((String id)->chosen.contains(id)?-1:
                    (EXAMPLES.contains(id)?EXAMPLES.indexOf(id):10))
                    .thenComparing(labels::get,String.CASE_INSENSITIVE_ORDER));
                rows.filter();
                rows.count();
            });
        });
    }
}
