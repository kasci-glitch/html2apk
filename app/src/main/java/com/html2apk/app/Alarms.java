package com.html2apk.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.Map;

/** Plánovanie pripomienok (denné aj jednorazové). Uložené v SharedPreferences, aby prežili reštart. */
public class Alarms {

    static final int STEPS_ID = 9999;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
    }

    static int piFlags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }

    static PendingIntent pi(Context c, int id, String json) {
        Intent i = new Intent(c, ReminderReceiver.class);
        i.setAction("com.html2apk.app.ALARM_" + id);
        if (json != null) i.putExtra("json", json);
        return PendingIntent.getBroadcast(c, id, i, piFlags());
    }

    public static void daily(Context c, int id, int h, int m, String title, String text) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id).put("type", "daily").put("h", h).put("m", m)
             .put("title", title).put("text", text);
            prefs(c).edit().putString("a_" + id, o.toString()).apply();
            arm(c, o);
        } catch (Exception ignored) { }
    }

    public static void at(Context c, int id, long when, String title, String text) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id).put("type", "at").put("when", when)
             .put("title", title).put("text", text);
            prefs(c).edit().putString("a_" + id, o.toString()).apply();
            arm(c, o);
        } catch (Exception ignored) { }
    }

    /** Interný denný budík tesne pred polnocou – uloží stav krokomera za deň. */
    public static void stepsSnapshot(Context c, boolean on) {
        if (!on) { cancel(c, STEPS_ID); return; }
        try {
            JSONObject o = new JSONObject();
            o.put("id", STEPS_ID).put("type", "steps").put("h", 23).put("m", 57);
            prefs(c).edit().putString("a_" + STEPS_ID, o.toString()).apply();
            arm(c, o);
        } catch (Exception ignored) { }
    }

    public static void cancel(Context c, int id) {
        prefs(c).edit().remove("a_" + id).apply();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pi(c, id, null));
    }

    public static void cancelRange(Context c, int from, int to) {
        for (int i = from; i <= to; i++) {
            if (prefs(c).contains("a_" + i)) cancel(c, i);
        }
    }

    static void arm(Context c, JSONObject o) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        int id = o.optInt("id");
        String type = o.optString("type");
        long t;
        if ("at".equals(type)) {
            t = o.optLong("when");
            if (t < System.currentTimeMillis() - 60_000) {
                prefs(c).edit().remove("a_" + id).apply();
                return;
            }
        } else {
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, o.optInt("h"));
            cal.set(Calendar.MINUTE, o.optInt("m"));
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= System.currentTimeMillis() + 5_000) cal.add(Calendar.DAY_OF_YEAR, 1);
            t = cal.getTimeInMillis();
        }
        PendingIntent p = pi(c, id, o.toString());
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, t, p);
            }
        } catch (SecurityException e) {
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
            else am.set(AlarmManager.RTC_WAKEUP, t, p);
        }
    }

    public static void rescheduleAll(Context c) {
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            if (!e.getKey().startsWith("a_")) continue;
            try { arm(c, new JSONObject(String.valueOf(e.getValue()))); } catch (Exception ignored) { }
        }
    }
}
