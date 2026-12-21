package id.jejak.lari;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.util.*;

/** Widget layar utama: km minggu ini dan jalan pintas ke tombol Mulai. */
public final class Widget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { paint(c); }

    static void paint(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        ComponentName n = new ComponentName(c, Widget.class);
        if (m == null || m.getAppWidgetIds(n).length == 0) return;
        List<Db.Run> runs = Db.get(c).runs();
        long[] st = new long[runs.size()]; double[] di = new double[st.length];
        double sum = 0; long mon = monday().getTimeInMillis();
        for (int i = 0; i < st.length; i++) { st[i] = runs.get(i).started; di[i] = runs.get(i).dist; if (st[i] >= mon) sum += di[i]; }
        int goal = Ui.pref(c).getInt("goal", 15), k = Plan.streak(st, di, goal * 1000.0, System.currentTimeMillis());
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_km, Fmt.km1(sum));
        v.setTextViewText(R.id.w_sub, k > 1 ? k + " minggu berturut-turut" : "dari " + goal + " km minggu ini");
        v.setProgressBar(R.id.w_bar, 100, (int) Math.min(100, sum / goal / 10), false);
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(n, v);
    }

    static Calendar monday() {
        Calendar c = Calendar.getInstance(); c.add(Calendar.DATE, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c;
    }
}
