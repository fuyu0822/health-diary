package com.luoluo.health;

import android.content.Context;

import com.luoluo.healthcore.MiApiCore;
import com.luoluo.healthcore.MiniJson;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 把小米返回的原始结构拢成界面直接能用的数据。首页、对话、通知都走这里。 */
public final class HealthRepo {

    /** 一天的五类数据。哪类没读到，对应的 has* 就是 false，界面据此说人话。 */
    public static class Day {
        public String sleepDay, stepsDay, hrDay, spo2Day, stressDay;
        public long sleepMinutes, sleepScore;
        /** 下标对应小米分期：1 深睡，2/3 浅睡，4 清醒，5 快速眼动。单位分钟。 */
        public final long[] stageMinutes = new long[6];
        public long steps, distance;
        public long hrAvg, hrMax, hrLast;
        public long spo2, stress;

        public boolean hasSleep() {
            return sleepMinutes > 0;
        }

        public boolean hasSteps() {
            return steps > 0;
        }

        public boolean hasHr() {
            return hrAvg > 0;
        }

        public boolean hasSpo2() {
            return spo2 > 0;
        }

        public boolean hasStress() {
            return stress > 0;
        }

        public boolean any() {
            return hasSleep() || hasSteps() || hasHr() || hasSpo2() || hasStress();
        }

        public long stageDeep() {
            return stageMinutes[1];
        }

        public long stageLight() {
            return stageMinutes[2] + stageMinutes[3];
        }

        public long stageAwake() {
            return stageMinutes[4];
        }

        public long stageRem() {
            return stageMinutes[5];
        }

        public long stageTotal() {
            return stageDeep() + stageLight() + stageAwake() + stageRem();
        }
    }

    private HealthRepo() {}

    /** 拿登录态；登录态过期就重新换一次并存回去。 */
    public static MiApiCore api(Context c) throws Exception {
        String sess = Store.loadSession(c);
        if (sess == null) throw new Exception("还没登录小米账号");
        MiApiCore api = MiApiCore.fromSession(MiniJson.parseObject(sess));
        if (!api.isReady()) {
            api.login();
            Store.saveSession(c, MiniJson.stringify(api.exportSession()));
        }
        return api;
    }

    /** 拉 [from, to] 这段时间的数据，每类都取最近有数据的那天。 */
    public static Day load(MiApiCore api, LocalDate from, LocalDate to) throws Exception {
        Day d = new Day();
        String f = from.toString();
        String t = to.toString();

        // ---- 步数：按天累加，取最近有步数的一天 ----
        Map<String, long[]> stepsByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("steps", f, t)) {
            String day = dateOf(it);
            Map<String, Object> v = valueOf(it);
            long[] a = stepsByDay.get(day);
            if (a == null) {
                a = new long[2];
                stepsByDay.put(day, a);
            }
            a[0] += num(v.get("steps"));
            a[1] += num(v.get("distance"));
        }
        for (Map.Entry<String, long[]> e : stepsByDay.entrySet()) {
            if (e.getValue()[0] > 0) {
                d.stepsDay = e.getKey();
                d.steps = e.getValue()[0];
                d.distance = e.getValue()[1];
            }
        }

        // ---- 睡眠：取最近一晚有时长的，顺手把分期分钟数攒出来 ----
        for (Map<String, Object> it : api.fetchKey("sleep", f, t)) {
            Map<String, Object> v = valueOf(it);
            long dur = num(v.get("duration"));
            if (dur <= 0) continue;
            String day = dateOf(it);
            if (d.sleepDay != null && day.compareTo(d.sleepDay) <= 0) continue;

            d.sleepDay = day;
            d.sleepMinutes = dur;
            Object score = v.get("score");
            d.sleepScore = num(score != null ? score : v.get("sleep_score"));
            Arrays.fill(d.stageMinutes, 0);
            Object items = v.get("items");
            if (items instanceof List) {
                for (Object o : (List<?>) items) {
                    if (!(o instanceof Map)) continue;
                    Map<?, ?> seg = (Map<?, ?>) o;
                    int state = (int) num(seg.get("state"));
                    long mins = (num(seg.get("end_time")) - num(seg.get("start_time"))) / 60;
                    if (state >= 1 && state <= 5 && mins > 0) d.stageMinutes[state] += mins;
                }
            }
        }

        // ---- 心率：按天算平均和最高，再记最近一次 ----
        Map<String, long[]> hrByDay = new LinkedHashMap<>();
        Map<String, long[]> hrLastByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("heart_rate", f, t)) {
            long bpm = num(valueOf(it).get("bpm"));
            if (bpm <= 0) continue;
            String day = dateOf(it);
            long[] a = hrByDay.get(day);
            if (a == null) {
                a = new long[3];
                hrByDay.put(day, a);
            }
            a[0] += bpm;
            a[1]++;
            if (bpm > a[2]) a[2] = bpm;

            long ts = num(it.get("time"));
            long[] last = hrLastByDay.get(day);
            if (last == null || ts > last[0]) hrLastByDay.put(day, new long[]{ts, bpm});
        }
        for (Map.Entry<String, long[]> e : hrByDay.entrySet()) {
            if (d.hrDay != null && e.getKey().compareTo(d.hrDay) <= 0) continue;
            long[] a = e.getValue();
            d.hrDay = e.getKey();
            d.hrAvg = a[0] / a[1];
            d.hrMax = a[2];
            long[] last = hrLastByDay.get(e.getKey());
            d.hrLast = last == null ? 0 : last[1];
        }

        // ---- 血氧 ----
        Map<String, Long> spo2ByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("spo2", f, t)) {
            Map<String, Object> v = valueOf(it);
            Object raw = v.get("spo2");
            long s = num(raw != null ? raw : v.get("value"));
            if (s <= 0) continue;
            String day = dateOf(it);
            Long old = spo2ByDay.get(day);
            if (old == null || s > old) spo2ByDay.put(day, s);
        }
        for (Map.Entry<String, Long> e : spo2ByDay.entrySet()) {
            if (d.spo2Day != null && e.getKey().compareTo(d.spo2Day) <= 0) continue;
            d.spo2Day = e.getKey();
            d.spo2 = e.getValue();
        }

        // ---- 压力 ----
        Map<String, Long> stressByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("stress", f, t)) {
            Map<String, Object> v = valueOf(it);
            long s = num(v.containsKey("stress") ? v.get("stress") : v.get("value"));
            if (s <= 0) continue;
            String day = dateOf(it);
            Long old = stressByDay.get(day);
            if (old == null || s > old) stressByDay.put(day, s);
        }
        for (Map.Entry<String, Long> e : stressByDay.entrySet()) {
            if (d.stressDay != null && e.getKey().compareTo(d.stressDay) <= 0) continue;
            d.stressDay = e.getKey();
            d.stress = e.getValue();
        }

        return d;
    }

    /** 近 7 天的三类数据，画趋势图用。下标 0 是 6 天前，6 是今天。 */
    public static class Series {
        public final float[] sleep = new float[7];   // 小时
        public final float[] steps = new float[7];
        public final float[] hr = new float[7];
        public final String[] labels = new String[7];

        public boolean hasAny() {
            for (int i = 0; i < 7; i++) {
                if (sleep[i] > 0 || steps[i] > 0 || hr[i] > 0) return true;
            }
            return false;
        }
    }

    /** 拉 [end-6, end] 这一周每天的睡眠小时数、步数、心率均值。 */
    public static Series loadSeries(MiApiCore api, LocalDate end) throws Exception {
        Series s = new Series();
        LocalDate start = end.minusDays(6);
        String f = start.toString();
        String t = end.toString();
        String[] week = {"一", "二", "三", "四", "五", "六", "日"};

        Map<String, Long> sleepByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("sleep", f, t)) {
            long dur = num(valueOf(it).get("duration"));
            if (dur <= 0) continue;
            String day = dateOf(it);
            Long old = sleepByDay.get(day);
            if (old == null || dur > old) sleepByDay.put(day, dur);
        }

        Map<String, Long> stepsByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("steps", f, t)) {
            String day = dateOf(it);
            long v = num(valueOf(it).get("steps"));
            Long old = stepsByDay.get(day);
            stepsByDay.put(day, old == null ? v : old + v);
        }

        Map<String, long[]> hrByDay = new LinkedHashMap<>();
        for (Map<String, Object> it : api.fetchKey("heart_rate", f, t)) {
            long bpm = num(valueOf(it).get("bpm"));
            if (bpm <= 0) continue;
            String day = dateOf(it);
            long[] a = hrByDay.get(day);
            if (a == null) {
                a = new long[2];
                hrByDay.put(day, a);
            }
            a[0] += bpm;
            a[1]++;
        }

        for (int i = 0; i < 7; i++) {
            LocalDate day = start.plusDays(i);
            String key = day.toString();
            s.labels[i] = week[day.getDayOfWeek().getValue() - 1];
            Long sleep = sleepByDay.get(key);
            if (sleep != null) s.sleep[i] = sleep / 60f;
            Long steps = stepsByDay.get(key);
            if (steps != null) s.steps[i] = steps;
            long[] hr = hrByDay.get(key);
            if (hr != null && hr[1] > 0) s.hr[i] = hr[0] / (float) hr[1];
        }
        return s;
    }

    /** 当前时间写成人话，AI 才知道「今天」「昨晚」是哪天。 */
    public static String nowText() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        String[] week = {"一", "二", "三", "四", "五", "六", "日"};
        int h = now.getHour();
        String period = periodOf(h);
        String minute = now.getMinute() > 0 ? now.getMinute() + "分" : "整";
        return now.getYear() + "年" + now.getMonthValue() + "月" + now.getDayOfMonth() + "日 星期"
                + week[now.getDayOfWeek().getValue() - 1] + " " + period + h + "点" + minute;
    }

    /** 血压记录的时间戳写成人话。 */
    public static String formatTime(long millis) {
        if (millis <= 0) return "";
        java.time.LocalDateTime dt = java.time.LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(millis), java.time.ZoneId.systemDefault());
        return dt.getMonthValue() + "月" + dt.getDayOfMonth() + "日 "
                + periodOf(dt.getHour()) + dt.getHour() + "点"
                + String.format(java.util.Locale.CHINA, "%02d", dt.getMinute()) + "分";
    }

    private static String periodOf(int hour) {
        if (hour < 6) return "凌晨";
        if (hour < 9) return "早上";
        if (hour < 12) return "上午";
        if (hour < 14) return "中午";
        if (hour < 18) return "下午";
        if (hour < 21) return "晚上";
        return "夜里";
    }

    /** 今天补充记录的东西（体重、血压、饮食）写成人话，AI 回答时要参考。 */
    public static String extraText(Context c) {
        StringBuilder sb = new StringBuilder();

        Map<String, Object> w = Store.latestWeight(c);
        if (w != null) {
            sb.append("最近体重：").append(String.format(java.util.Locale.CHINA, "%.1f", doubleOf(w.get("kg"))))
                    .append("公斤（").append(Store.dayOf(num(w.get("t")))).append("）。\n");
        }

        Map<String, Object> bp = Store.latestBp(c);
        if (bp != null) {
            sb.append("最近血压：").append(num(bp.get("sys"))).append("/").append(num(bp.get("dia")))
                    .append("（").append(formatTime(num(bp.get("t")))).append("）。\n");
        }

        List<Map<String, Object>> diet = Store.loadDiet(c, Store.today());
        if (!diet.isEmpty()) {
            String[] names = {"早餐", "午餐", "晚餐", "加餐"};
            long total = 0;
            StringBuilder d = new StringBuilder();
            for (Map<String, Object> it : diet) {
                int meal = (int) num(it.get("meal"));
                long kcal = num(it.get("kcal"));
                d.append(meal >= 0 && meal < names.length ? names[meal] : "").append(" ")
                        .append(it.get("name")).append(" ").append(num(it.get("grams"))).append("克");
                if (kcal > 0) {
                    d.append("（").append(kcal).append("千卡）");
                    total += kcal;
                }
                d.append("；");
            }
            sb.append("今天饮食：").append(d);
            if (total > 0) sb.append("合计约").append(total).append("千卡");
            sb.append("。\n");
        }
        return sb.toString();
    }

    private static double doubleOf(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }

    /** 最近两小时的心率/血氧/压力，加上昨晚睡眠和今天步数，写成人话给 AI。 */
    public static String recentText(MiApiCore api) {
        StringBuilder sb = new StringBuilder();
        try {
            String today = LocalDate.now().toString();
            String yesterday = LocalDate.now().minusDays(1).toString();
            long now = System.currentTimeMillis() / 1000;
            long from = now - 2 * 3600;

            int hrN = 0;
            long hrSum = 0, hrMax = 0;
            for (Map<String, Object> it : api.fetchKey("heart_rate", today, today)) {
                if (num(it.get("time")) < from) continue;
                long bpm = num(valueOf(it).get("bpm"));
                if (bpm <= 0) continue;
                hrN++;
                hrSum += bpm;
                if (bpm > hrMax) hrMax = bpm;
            }
            if (hrN > 0) {
                sb.append("最近两小时心率：测了").append(hrN).append("次，均值")
                        .append(hrSum / hrN).append("，最高").append(hrMax).append("。\n");
            } else {
                sb.append("最近两小时没读到心率。\n");
            }

            long spo2 = 0;
            for (Map<String, Object> it : api.fetchKey("spo2", today, today)) {
                if (num(it.get("time")) < from) continue;
                Map<String, Object> v = valueOf(it);
                Object raw = v.get("spo2");
                long s = num(raw != null ? raw : v.get("value"));
                if (s > spo2) spo2 = s;
            }
            sb.append(spo2 > 0 ? "最近血氧：" + spo2 + "%。\n" : "最近没测血氧。\n");

            long stress = 0;
            for (Map<String, Object> it : api.fetchKey("stress", today, today)) {
                if (num(it.get("time")) < from) continue;
                Map<String, Object> v = valueOf(it);
                long s = num(v.containsKey("stress") ? v.get("stress") : v.get("value"));
                if (s > stress) stress = s;
            }
            sb.append(stress > 0 ? "最近压力：" + stress + "分。\n" : "最近没测压力。\n");

            long dur = 0;
            for (Map<String, Object> it : api.fetchKey("sleep", yesterday, today)) {
                long d = num(valueOf(it).get("duration"));
                if (d > dur) dur = d;
            }
            sb.append(dur > 0
                    ? "昨晚睡了 " + (dur / 60) + " 小时 " + (dur % 60) + " 分。\n"
                    : "昨晚的睡眠没读到。\n");

            long steps = 0;
            for (Map<String, Object> it : api.fetchKey("steps", today, today)) {
                steps += num(valueOf(it).get("steps"));
            }
            sb.append("今天走了 ").append(steps).append(" 步。\n");
        } catch (Exception e) {
            sb.append("数据没拉下来：").append(shortMsg(e));
        }
        return sb.toString();
    }

    /** item 的 value 可能是已经解析好的 Map，也可能是 JSON 字符串。 */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> valueOf(Map<String, Object> item) {
        Object raw = item.get("value");
        if (raw instanceof Map) return (Map<String, Object>) raw;
        if (raw instanceof String) {
            try {
                return MiniJson.parseObject((String) raw);
            } catch (Exception ignored) {
                return new LinkedHashMap<>();
            }
        }
        return new LinkedHashMap<>();
    }

    public static long num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).longValue();
        try {
            return (long) Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }

    /** item 的时间戳按它自带的时区换算成日期。 */
    public static String dateOf(Map<String, Object> item) {
        long ts = num(item.get("time"));
        long off = num(item.get("zone_offset"));
        if (off == 0) off = 28800;
        if (ts < 1000000000L) ts = ts * 1000;
        return Instant.ofEpochSecond(ts)
                .atZone(ZoneOffset.ofTotalSeconds((int) off))
                .toLocalDate()
                .toString();
    }

    /** 某天用「今天」「昨天」说，其余用「12月1日」这种长辈一眼看懂的写法。 */
    public static String whenLabel(String day) {
        if (day == null) return "";
        LocalDate today = LocalDate.now();
        if (day.equals(today.toString())) return "今天";
        if (day.equals(today.minusDays(1).toString())) return "昨天";
        try {
            LocalDate d = LocalDate.parse(day);
            return d.getMonthValue() + "月" + d.getDayOfMonth() + "日";
        } catch (Exception e) {
            return day;
        }
    }

    public static String shortMsg(Exception e) {
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) m = e.getClass().getSimpleName();
        return m.length() > 80 ? m.substring(0, 80) : m;
    }
}
