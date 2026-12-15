package local.zapret.mobile;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import java.util.*;

final class Apps {
    static final String YT="com.google.android.youtube", DC="com.discord";
    static Set<String> selected(SharedPreferences prefs) {
        Set<String> result = new TreeSet<>(prefs.getStringSet("extra", Collections.emptySet()));
        if (prefs.getBoolean(YT,true)) result.add(YT);
        if (prefs.getBoolean(DC,true)) result.add(DC);
        return result;
    }
    static void choose(Activity activity, SharedPreferences prefs, Runnable refresh) {
        PackageManager pm = activity.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String,String> labels = new HashMap<>();
        for (ResolveInfo item : pm.queryIntentActivities(launcher,0)) {
            String id = item.activityInfo.packageName;
            if (id.equals(activity.getPackageName()) || id.equals(YT) || id.equals(DC)) continue;
            labels.put(id, item.loadLabel(pm).toString());
        }
        List<String> ids = new ArrayList<>(labels.keySet());
        Collections.sort(ids, (a,b)->labels.get(a).compareToIgnoreCase(labels.get(b)));
        Set<String> chosen = new HashSet<>(prefs.getStringSet("extra",Collections.emptySet()));
        chosen.retainAll(ids);
        boolean[] checked = new boolean[ids.size()];
        String[] rows = new String[ids.size()];
        for (int i=0;i<ids.size();i++) {
            String id=ids.get(i);
            checked[i]=chosen.contains(id);
            rows[i]=labels.get(id)+"\n"+id;
        }
        new AlertDialog.Builder(activity).setTitle("Другие приложения")
            .setMultiChoiceItems(rows,checked,(d,i,on)->{
                if(on) chosen.add(ids.get(i)); else chosen.remove(ids.get(i));
            }).setNegativeButton("Отмена",null)
            .setPositiveButton("Сохранить",(d,i)->{
                if (!Tunnel.active) {
                    prefs.edit().putStringSet("extra",new HashSet<>(chosen)).apply();
                    refresh.run();
                }
            }).show();
    }
}
