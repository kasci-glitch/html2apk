package com.html2apk.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Krokomer zo senzora TYPE_STEP_COUNTER (počíta od zapnutia telefónu).
 * Rozdiel medzi čítaniami pripočítava k dnešnému dňu.
 */
public class StepStore {

    static String day(Date d) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d);
    }

    static boolean permitted(Context c) {
        if (Build.VERSION.SDK_INT < 29) return true;
        return c.checkSelfPermission("android.permission.ACTIVITY_RECOGNITION") == PackageManager.PERMISSION_GRANTED;
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("steps", Context.MODE_PRIVATE);
    }

    public static synchronized int update(Context c, float counter) {
        SharedPreferences p = prefs(c);
        float last = p.getFloat("last", -1f);
        String d = day(new Date());
        int today = p.getInt("s_" + d, 0);
        if (last >= 0) {
            float delta = counter >= last ? counter - last : counter; // po reštarte senzor začína od nuly
            if (delta > 0 && delta < 100000) today += (int) delta;
        }
        p.edit().putFloat("last", counter).putInt("s_" + d, today).apply();
        return today;
    }

    public static int today(Context c) {
        return prefs(c).getInt("s_" + day(new Date()), 0);
    }

    public static String json(Context c) {
        JSONObject o = new JSONObject();
        SharedPreferences p = prefs(c);
        Calendar cal = Calendar.getInstance();
        for (int i = 0; i < 60; i++) {
            String k = day(cal.getTime());
            if (p.contains("s_" + k)) {
                try { o.put(k, p.getInt("s_" + k, 0)); } catch (Exception ignored) { }
            }
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return o.toString();
    }
}
