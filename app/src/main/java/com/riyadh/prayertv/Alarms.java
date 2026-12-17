package com.riyadh.prayertv;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

/** يحفظ جدول المواعيد اللي تحسبه الصفحة، ويضبط منبه النظام على الموعد القادم. */
final class Alarms {
    static final int ADHAN = 0, IQAMA = 1;
    private static final long MINUTE = 60_000L;

    private Alarms() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("alarms", Context.MODE_PRIVATE);
    }

    /** الصيغة: دقيقة,نوع,رقم الصلاة,جمعة مفصولة بفاصلة منقوطة ومرتبة بالوقت. */
    static void save(Context c, String schedule, int muezzin) {
        prefs(c).edit().putString("list", schedule).putInt("muezzin", muezzin).apply();
        next(c);
    }

    static void next(Context c) {
        long now = System.currentTimeMillis();
        for (String row : prefs(c).getString("list", "").split(";")) {
            String[] f = row.split(",");
            if (f.length != 4) continue;
            long at = Long.parseLong(f[0]) * MINUTE;
            if (at <= now) continue;
            set(c, 1, at, Integer.parseInt(f[1]), Integer.parseInt(f[2]), f[3].equals("1"));
            return;
        }
        manager(c).cancel(pending(c, 1, new Intent(c, AlarmReceiver.class)));
    }

    static void test(Context c, int type) {
        set(c, 2, System.currentTimeMillis() + 15_000L, type, 3, false);
    }

    private static void set(Context c, int code, long at, int type, int prayer, boolean friday) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction("ring")
                .putExtra("at", at).putExtra("type", type).putExtra("prayer", prayer).putExtra("friday", friday);
        AlarmManager m = manager(c);
        PendingIntent p = pending(c, code, i);
        if (Build.VERSION.SDK_INT >= 31 && !m.canScheduleExactAlarms()) {
            m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            return;
        }
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, Main.class), PendingIntent.FLAG_IMMUTABLE);
        m.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open), p);
    }

    private static AlarmManager manager(Context c) {
        return (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
    }

    private static PendingIntent pending(Context c, int code, Intent i) {
        return PendingIntent.getBroadcast(c, code, i.setAction("ring"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
