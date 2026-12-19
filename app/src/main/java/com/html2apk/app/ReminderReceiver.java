package com.html2apk.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

public class ReminderReceiver extends BroadcastReceiver {

    static final String CHANNEL = "pripomienky";

    @Override
    public void onReceive(Context c, Intent intent) {
        String js = intent.getStringExtra("json");
        if (js == null) return;
        JSONObject o;
        try { o = new JSONObject(js); } catch (Exception e) { return; }
        String type = o.optString("type");
        int id = o.optInt("id");

        if ("steps".equals(type)) {
            Alarms.arm(c, o); // na zajtra
            snapshotSteps(c);
            return;
        }

        show(c, id, o.optString("title"), o.optString("text"));

        if ("daily".equals(type)) Alarms.arm(c, o);
        else Alarms.prefs(c).edit().remove("a_" + id).apply();
    }

    static void show(Context c, int id, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Pripomienky", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Voda, jedlo, váženie, pohyb, pôst");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, Alarms.piFlags());

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL)
                : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat)
         .setContentTitle(title)
         .setContentText(text)
         .setStyle(new Notification.BigTextStyle().bigText(text))
         .setAutoCancel(true)
         .setContentIntent(pi);
        if (Build.VERSION.SDK_INT >= 21) b.setColor(0xFF178A55);
        if (Build.VERSION.SDK_INT < 26) b.setDefaults(Notification.DEFAULT_ALL);
        try { nm.notify(id, b.build()); } catch (SecurityException ignored) { }
    }

    private static class Once implements SensorEventListener {
        boolean done;
        final Context c; final SensorManager sm; final PendingResult pr;
        Once(Context c, SensorManager sm, PendingResult pr) { this.c = c; this.sm = sm; this.pr = pr; }
        @Override public void onSensorChanged(SensorEvent e) {
            if (done) return;
            done = true;
            StepStore.update(c, e.values[0]);
            sm.unregisterListener(this);
            WidgetProvider.updateAll(c);
            pr.finish();
        }
        @Override public void onAccuracyChanged(Sensor s, int a) { }
    }

    void snapshotSteps(Context c) {
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (s == null || !StepStore.permitted(c)) return;
        final PendingResult pr = goAsync();
        final Once l = new Once(c.getApplicationContext(), sm, pr);
        Handler h = new Handler(Looper.getMainLooper());
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL, h);
        h.postDelayed(() -> {
            if (!l.done) {
                l.done = true;
                sm.unregisterListener(l);
                pr.finish();
            }
        }, 8000);
    }
}
