package com.riyadh.prayertv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;

/** يشغّل الصوت ويعرض شريطًا أعلى الشاشة فوق أي تطبيق. */
public class AdhanService extends Service implements AudioManager.OnAudioFocusChangeListener {
    private static final String[] NAMES = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"};
    private static final String CHANNEL = "adhan";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable finish = new Runnable() {
        @Override public void run() { stopSelf(); }
    };
    private MediaPlayer player;
    private View banner;

    static void play(Context c, int type, int prayer, boolean friday) {
        Intent i = new Intent(c, AdhanService.class)
                .putExtra("type", type).putExtra("prayer", prayer).putExtra("friday", friday);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        boolean stop = i == null || "stop".equals(i.getAction());
        int type = stop ? 0 : i.getIntExtra("type", 0);
        int prayer = stop ? 0 : i.getIntExtra("prayer", 0);
        String name = !stop && i.getBooleanExtra("friday", false) ? "الجمعة" : NAMES[prayer];
        String title = type == Alarms.IQAMA ? "أقيمت صلاة " + name : "حان الآن أذان " + name;
        if (stop) {
            stopSelf();
            return START_NOT_STICKY;
        }
        notify(title);
        release();
        hideBanner();
        ((AudioManager) getSystemService(AUDIO_SERVICE)).requestAudioFocus(this,
                AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        int muezzin = Alarms.prefs(this).getInt("muezzin", 1);
        String first = muezzin == 2 ? "adhan2.mp3" : "adhan.mp3", second = muezzin == 2 ? "adhan.mp3" : "adhan2.mp3";
        boolean ok = type == Alarms.IQAMA ? start("iqama.wav")
                : prayer == 0 && start("adhan-fajr.mp3") || start(first) || start(second) || start("tone.wav");
        handler.removeCallbacks(finish);
        handler.postDelayed(finish, ok ? 600_000L : 30_000L);
        if (!Main.visible) showBanner(title);
        return START_NOT_STICKY;
    }

    private boolean start(String asset) {
        release();
        try (AssetFileDescriptor f = getAssets().openFd(asset)) {
            player = new MediaPlayer();
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK); // الجهاز ما ينام وسط الأذان
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setDataSource(f.getFileDescriptor(), f.getStartOffset(), f.getLength());
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) { stopSelf(); }
            });
            player.prepare();
            player.start();
            return true;
        } catch (IOException | IllegalStateException e) {
            release();
            return false;
        }
    }

    private void notify(String title) {
        NotificationManager m = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "الأذان والإقامة", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            m.createNotificationChannel(ch);
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this).setPriority(Notification.PRIORITY_MAX);
        }
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, AdhanService.class).setAction("stop"),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = b.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText("مواقيت الرياض")
                .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open).setDeleteIntent(stop).addAction(0, "إيقاف", stop).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(1, n);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void showBanner(String title) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return; // يبقى الصوت والإشعار
        LinearLayout row = new LinearLayout(this) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (e.getAction() == KeyEvent.ACTION_UP) stopSelf();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(Color.rgb(0xfb, 0xf3, 0xe6));
        row.setPadding(dp(32), dp(14), dp(32), dp(14));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(26);
        t.setTextColor(Color.rgb(0x34, 0x17, 0x0b));
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Button b = new Button(this);
        b.setText("إيقاف");
        b.setTextSize(18);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.rgb(0x0c, 0x6b, 0x74));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopSelf(); }
        });
        row.addView(b);
        int kind = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT, kind,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.OPAQUE);
        p.gravity = Gravity.TOP;
        try {
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(row, p);
            banner = row;
            b.requestFocus();
        } catch (RuntimeException e) {
            banner = null; // بعض الأجهزة تمنع الشريط، والصوت يكمل
        }
    }

    private void hideBanner() {
        if (banner != null) ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(banner);
        banner = null;
    }

    private void release() {
        if (player != null) player.release();
        player = null;
    }

    @Override
    public void onAudioFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_LOSS) stopSelf(); // المستخدم شغّل شيئًا ثانيًا
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(finish);
        release();
        hideBanner();
        ((AudioManager) getSystemService(AUDIO_SERVICE)).abandonAudioFocus(this);
        Main.soundEnded();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
