package com.luoluo.health;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.luoluo.healthcore.AiClient;
import com.luoluo.healthcore.MiApiCore;

import java.time.LocalDate;
import java.util.Calendar;

/** 每天早上八点自己醒一次，把昨天的情况拢成一屏通知。 */
public class DailyReceiver extends BroadcastReceiver {

    private static final String CHANNEL = "daily";
    private static final int NOTIFY_ID = 8001;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        android.util.Log.d("DailyReceiver", "onReceive action=" + intent.getAction());
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                String text = buildSummary(ctx);
                android.util.Log.d("DailyReceiver", "summary=" + text);
                notify(ctx, text);
            } catch (Exception e) {
                android.util.Log.e("DailyReceiver", "summary failed", e);
                notify(ctx, "今天没连上小米，点进来看看吧");
            } finally {
                pending.finish();
            }
        }).start();
        schedule(ctx);
    }

    private String buildSummary(Context ctx) throws Exception {
        if (Store.loadSession(ctx) == null) return "还没登录小米账号，点进来登一次就好";

        Store.applyAi(ctx);
        MiApiCore api = HealthRepo.api(ctx);

        LocalDate today = LocalDate.now();
        HealthRepo.Day d = HealthRepo.load(api, today.minusDays(1), today);
        if (!d.any()) return "这两天的数据还没传上来，点进来看看";

        // 首页当天已经写过简报就复用，省一次调用
        String cached = Store.loadBrief(ctx, today.toString());
        if (cached != null) return cached;

        String data = dataText(d);
        if (Store.aiReady()) {
            try {
                String sys = "你是一个陪长辈看身体的助手。现在是：" + HealthRepo.nowText() + "。\n"
                        + "每天早上一份简报，说三句以内的白话，"
                        + "先说昨天睡得怎么样，再说动得多不多，最后给一句实在的提醒。"
                        + "不吓人、不用专业词、不用 markdown、不列条目。\n"
                        + "对方情况：" + Store.profileText(ctx);
                String answer = AiClient.chat(AiClient.msgs(AiClient.sys(sys), AiClient.user(data)), 400);
                if (answer != null && answer.trim().length() > 8) {
                    String text = answer.trim();
                    Store.saveBrief(ctx, today.toString(), text);
                    return text;
                }
            } catch (Exception e) {
                android.util.Log.w("DailyReceiver", "AI 简报失败，用本地文案", e);
            }
        }
        return localText(d);
    }

    private String dataText(HealthRepo.Day d) {
        StringBuilder sb = new StringBuilder();
        if (d.hasSleep()) {
            sb.append("昨晚睡眠：").append(d.sleepMinutes / 60).append("小时")
                    .append(d.sleepMinutes % 60).append("分");
            if (d.sleepScore > 0) sb.append("，睡眠分").append(d.sleepScore);
            sb.append("\n");
        } else {
            sb.append("昨晚睡眠：没读到\n");
        }
        sb.append("昨天步数：").append(d.steps).append("\n");
        sb.append(d.hasHr()
                ? "昨天心率均值" + d.hrAvg + "，最高" + d.hrMax + "\n"
                : "昨天心率没读到\n");
        sb.append(d.hasSpo2() ? "昨天血氧最高：" + d.spo2 + "%\n" : "昨天血氧没测\n");
        sb.append(d.hasStress() ? "昨天压力最高：" + d.stress + "分" : "昨天压力没测");
        return sb.toString();
    }

    private String localText(HealthRepo.Day d) {
        StringBuilder sb = new StringBuilder();
        if (d.hasSleep()) {
            sb.append("昨晚睡了 ").append(d.sleepMinutes / 60).append(" 小时 ")
                    .append(d.sleepMinutes % 60).append(" 分。\n");
        }
        sb.append("昨天走了 ").append(d.steps).append(" 步");
        if (d.hasHr()) sb.append("，心率均值 ").append(d.hrAvg).append("，最高 ").append(d.hrMax);
        sb.append("。");
        return sb.toString();
    }

    /** 给界面上的「试一下」按钮用：当场跑一遍，不等到明天。 */
    public static void testNow(Context ctx) {
        new Thread(() -> {
            try {
                String text = new DailyReceiver().buildSummary(ctx);
                android.util.Log.d("DailyReceiver", "test summary=" + text);
                new DailyReceiver().notify(ctx, text);
            } catch (Exception e) {
                android.util.Log.e("DailyReceiver", "test failed", e);
                new DailyReceiver().notify(ctx, "今天没连上小米，点进来看看吧");
            }
        }).start();
    }

    private void notify(Context ctx, String text) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "每天的身体小结",
                    NotificationManager.IMPORTANCE_DEFAULT);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(ctx, CHANNEL);
        } else {
            b = new Notification.Builder(ctx);
        }
        b.setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("今天的你")
                .setContentText(text.split("\n")[0])
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi);
        nm.notify(NOTIFY_ID, b.build());
    }

    /** 每天 8:00 叫一次。重启也会被重新叫起来。 */
    public static void schedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(ctx, DailyReceiver.class);
        i.setAction("com.luoluo.health.DAILY");
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 100, i,
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);

        long next = nextEightAm();
        if (Build.VERSION.SDK_INT >= 23) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        } else {
            am.set(AlarmManager.RTC_WAKEUP, next, pi);
        }
    }

    private static long nextEightAm() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 8);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
    }
}
