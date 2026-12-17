package com.riyadh.prayertv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** يستقبل موعد الأذان أو الإقامة، ويعيد ضبط المواعيد بعد تشغيل الجهاز أو تغيير الساعة. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        // موعد فات من أكثر من دقيقتين (الجهاز كان نايم) ما نشغله
        if ("ring".equals(i.getAction()) && Math.abs(System.currentTimeMillis() - i.getLongExtra("at", 0)) < 120_000L) {
            AdhanService.play(c, i.getIntExtra("type", 0), i.getIntExtra("prayer", 0), i.getBooleanExtra("friday", false));
        }
        Alarms.next(c);
    }
}
