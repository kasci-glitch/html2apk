package com.html2apk.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import java.util.Date;

/** Widget na plochu: zostatok kalórií, voda, kroky. Dáta posiela appka cez Android.updateWidget(). */
public class WidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        RemoteViews v = views(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    static RemoteViews views(Context c) {
        SharedPreferences p = c.getSharedPreferences("widget", Context.MODE_PRIVATE);
        String today = StepStore.day(new Date());
        boolean fresh = today.equals(p.getString("day", ""));
        int goal = p.getInt("goal", 0);
        int eaten = fresh ? p.getInt("eaten", 0) : 0;
        int burn = fresh ? p.getInt("burn", 0) : 0;
        int water = fresh ? p.getInt("water", 0) : 0;
        int wgoal = p.getInt("wgoal", 8);
        int steps = Math.max(fresh ? p.getInt("steps", 0) : 0, StepStore.today(c));
        int left = goal - eaten + burn;

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        if (goal <= 0) {
            v.setTextViewText(R.id.w_left, "–");
            v.setTextViewText(R.id.w_left_lbl, "otvor appku a vyplň profil");
        } else {
            v.setTextViewText(R.id.w_left, String.valueOf(Math.abs(left)));
            v.setTextViewText(R.id.w_left_lbl, left < 0 ? "kcal nad cieľ" : "kcal zostáva");
        }
        int max = Math.max(1, goal + burn);
        v.setProgressBar(R.id.w_prog, max, Math.min(eaten, max), false);
        v.setTextViewText(R.id.w_water, "Voda " + water + "/" + wgoal);
        v.setTextViewText(R.id.w_steps, String.format(java.util.Locale.US, "%,d krokov", steps).replace(',', ' '));

        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 7, i, Alarms.piFlags()));
        return v;
    }

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        int[] ids = m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews v = views(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }
}
