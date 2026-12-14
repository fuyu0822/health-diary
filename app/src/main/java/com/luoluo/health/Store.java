package com.luoluo.health;

import android.content.Context;
import android.content.SharedPreferences;

import com.luoluo.healthcore.AiClient;
import com.luoluo.healthcore.MiniJson;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 登录态、档案、AI 配置、外观、血压都放本地，密钥不落地到源码里。 */
public final class Store {
    private static final String FILE = "health";
    private static final String KEY_SESSION = "session";
    private static final String KEY_PROFILE = "profile";
    private static final String KEY_AI = "ai";
    private static final String KEY_BRIEF_DAY = "brief_day";
    private static final String KEY_BRIEF_TEXT = "brief_text";
    private static final String KEY_NICKNAME = "nickname";
    private static final String KEY_EMERGENCY_NAME = "emergency_name";
    private static final String KEY_EMERGENCY_PHONE = "emergency_phone";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_ACCENT = "accent";
    private static final String KEY_FONT_SCALE = "font_scale";
    private static final String KEY_FIRST_RUN = "first_run";
    private static final String KEY_BP = "bp";

    /** 没填目标步数时按这个算，对长辈不算高。 */
    public static final long DEFAULT_STEP_GOAL = 6000;

    private Store() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ---------- 小米登录态 ----------

    public static void saveSession(Context c, String json) {
        sp(c).edit().putString(KEY_SESSION, json).apply();
    }

    public static String loadSession(Context c) {
        return sp(c).getString(KEY_SESSION, null);
    }

    public static void clear(Context c) {
        sp(c).edit().remove(KEY_SESSION).apply();
    }

    // ---------- 个人档案 ----------

    public static void saveProfile(Context c, String json) {
        sp(c).edit().putString(KEY_PROFILE, json).apply();
    }

    public static String loadProfile(Context c) {
        return sp(c).getString(KEY_PROFILE, null);
    }

    private static Map<String, Object> profile(Context c) {
        String raw = loadProfile(c);
        if (raw == null) return new LinkedHashMap<>();
        try {
            return MiniJson.parseObject(raw);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    public static long stepGoal(Context c) {
        Object v = profile(c).get("stepGoal");
        if (v == null) return DEFAULT_STEP_GOAL;
        try {
            long g = Long.parseLong(String.valueOf(v).trim());
            return g > 0 ? g : DEFAULT_STEP_GOAL;
        } catch (Exception e) {
            return DEFAULT_STEP_GOAL;
        }
    }

    /** 档案写成人话，塞给 AI。 */
    public static String profileText(Context c) {
        Map<String, Object> m = profile(c);
        StringBuilder sb = new StringBuilder();
        String nick = nickname(c);
        if (!nick.isEmpty()) sb.append("称呼").append(nick).append("，");
        Object h = m.get("height");
        Object w = m.get("weight");
        Object a = m.get("age");
        Object g = m.get("gender");
        if (h != null) sb.append("身高").append(h).append("厘米，");
        if (w != null) sb.append("体重").append(w).append("公斤，");
        if (a != null) sb.append(a).append("岁，");
        if (g != null) sb.append(String.valueOf(g)).append("，");
        Object goal = m.get("stepGoal");
        if (goal != null) sb.append("每天目标").append(goal).append("步，");
        if (sb.length() == 0) return "（还没填身高体重年龄）";
        return sb.substring(0, sb.length() - 1);
    }

    // ---------- AI 接口配置 ----------

    public static void saveAi(Context c, String endpoint, String key, String model) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("endpoint", endpoint);
        m.put("key", key);
        m.put("model", model);
        sp(c).edit().putString(KEY_AI, MiniJson.stringify(m)).apply();
    }

    /** 没在 App 里填过就返回 null。 */
    public static String[] loadAi(Context c) {
        String raw = sp(c).getString(KEY_AI, null);
        if (raw == null) return null;
        try {
            Map<String, Object> m = MiniJson.parseObject(raw);
            return new String[]{
                    String.valueOf(m.get("endpoint") == null ? "" : m.get("endpoint")),
                    String.valueOf(m.get("key") == null ? "" : m.get("key")),
                    String.valueOf(m.get("model") == null ? "" : m.get("model"))
            };
        } catch (Exception e) {
            return null;
        }
    }

    /** 把配置注入 AiClient。App 里填过就用填的，否则退回编译时的默认值。 */
    public static void applyAi(Context c) {
        String[] ai = loadAi(c);
        if (ai != null && !ai[0].isEmpty()) {
            AiClient.ENDPOINT = ai[0];
            AiClient.KEY = ai[1];
            AiClient.MODEL = ai[2];
        } else {
            AiClient.ENDPOINT = BuildConfig.AI_ENDPOINT;
            AiClient.KEY = BuildConfig.AI_KEY;
            AiClient.MODEL = BuildConfig.AI_MODEL;
        }
    }

    public static boolean aiReady() {
        return AiClient.KEY != null && !AiClient.KEY.trim().isEmpty()
                && AiClient.MODEL != null && !AiClient.MODEL.trim().isEmpty();
    }

    // ---------- 当天简报缓存：同一天只让 AI 写一次 ----------

    public static String loadBrief(Context c, String day) {
        if (!day.equals(sp(c).getString(KEY_BRIEF_DAY, null))) return null;
        String text = sp(c).getString(KEY_BRIEF_TEXT, null);
        return text == null || text.trim().isEmpty() ? null : text;
    }

    public static void saveBrief(Context c, String day, String text) {
        sp(c).edit()
                .putString(KEY_BRIEF_DAY, day)
                .putString(KEY_BRIEF_TEXT, text)
                .apply();
    }

    // ---------- 称呼与紧急联系人 ----------

    public static String nickname(Context c) {
        String s = sp(c).getString(KEY_NICKNAME, "");
        return s == null ? "" : s.trim();
    }

    public static void setNickname(Context c, String v) {
        sp(c).edit().putString(KEY_NICKNAME, v == null ? "" : v.trim()).apply();
    }

    public static String emergencyName(Context c) {
        String s = sp(c).getString(KEY_EMERGENCY_NAME, "");
        return s == null ? "" : s.trim();
    }

    public static String emergencyPhone(Context c) {
        String s = sp(c).getString(KEY_EMERGENCY_PHONE, "");
        return s == null ? "" : s.trim();
    }

    public static void setEmergency(Context c, String name, String phone) {
        sp(c).edit()
                .putString(KEY_EMERGENCY_NAME, name == null ? "" : name.trim())
                .putString(KEY_EMERGENCY_PHONE, phone == null ? "" : phone.trim())
                .apply();
    }

    // ---------- 外观 ----------

    /** 0 浅色，1 深色。 */
    public static int themeMode(Context c) {
        return sp(c).getInt(KEY_THEME_MODE, 0);
    }

    public static void setThemeMode(Context c, int mode) {
        sp(c).edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    /** 0 蓝，1 紫，2 粉，3 琥珀，4 薄荷。 */
    public static int accent(Context c) {
        return sp(c).getInt(KEY_ACCENT, 0);
    }

    public static void setAccent(Context c, int index) {
        sp(c).edit().putInt(KEY_ACCENT, index).apply();
    }

    /** 0 标准，1 大，2 特大，3 超大。 */
    public static int fontScale(Context c) {
        return sp(c).getInt(KEY_FONT_SCALE, 1);
    }

    public static void setFontScale(Context c, int index) {
        sp(c).edit().putInt(KEY_FONT_SCALE, index).apply();
    }

    // ---------- 首次使用 ----------

    public static boolean isFirstRun(Context c) {
        return sp(c).getBoolean(KEY_FIRST_RUN, true);
    }

    public static void setFirstRun(Context c, boolean first) {
        sp(c).edit().putBoolean(KEY_FIRST_RUN, first).apply();
    }

    // ---------- 血压：手环测不了，手动记 ----------

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> loadBp(Context c) {
        List<Map<String, Object>> out = new ArrayList<>();
        String raw = sp(c).getString(KEY_BP, null);
        if (raw == null) return out;
        try {
            Object v = MiniJson.parse(raw);
            if (v instanceof List) {
                for (Object o : (List<?>) v) {
                    if (o instanceof Map) out.add((Map<String, Object>) o);
                }
            }
        } catch (Exception ignored) {
            // 读不出来就当没有
        }
        return out;
    }

    public static void addBp(Context c, long sys, long dia) {
        List<Map<String, Object>> list = loadBp(c);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", System.currentTimeMillis());
        m.put("sys", sys);
        m.put("dia", dia);
        list.add(0, m);
        sp(c).edit().putString(KEY_BP, MiniJson.stringify(list)).apply();
    }

    public static void deleteBp(Context c, int index) {
        List<Map<String, Object>> list = loadBp(c);
        if (index < 0 || index >= list.size()) return;
        list.remove(index);
        sp(c).edit().putString(KEY_BP, MiniJson.stringify(list)).apply();
    }

    /** 最近一次血压，没有就返回 null。 */
    public static Map<String, Object> latestBp(Context c) {
        List<Map<String, Object>> list = loadBp(c);
        return list.isEmpty() ? null : list.get(0);
    }

    // ---------- 饮食：按天存，每条是「哪一餐 + 吃了什么 + 多少克 + AI 算出的千卡」 ----------

    private static final String KEY_DIET = "diet";

    /** kcal 为 -1 表示还没算出来。 */
    public static final long KCAL_UNKNOWN = -1;

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> loadDiet(Context c, String day) {
        List<Map<String, Object>> out = new ArrayList<>();
        String raw = sp(c).getString(KEY_DIET, null);
        if (raw == null) return out;
        try {
            Object v = MiniJson.parseObject(raw).get(day);
            if (v instanceof List) {
                for (Object o : (List<?>) v) {
                    if (o instanceof Map) out.add((Map<String, Object>) o);
                }
            }
        } catch (Exception ignored) {
            // 读不出来就当这天没记
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public static void saveDiet(Context c, String day, List<Map<String, Object>> items) {
        Map<String, Object> all = new LinkedHashMap<>();
        String raw = sp(c).getString(KEY_DIET, null);
        if (raw != null) {
            try {
                all = MiniJson.parseObject(raw);
            } catch (Exception ignored) {
                all = new LinkedHashMap<>();
            }
        }
        all.put(day, items);
        sp(c).edit().putString(KEY_DIET, MiniJson.stringify(all)).apply();
    }

    // ---------- 体重：一天一条，新的在前 ----------

    private static final String KEY_WEIGHT = "weight";

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> loadWeights(Context c) {
        List<Map<String, Object>> out = new ArrayList<>();
        String raw = sp(c).getString(KEY_WEIGHT, null);
        if (raw == null) return out;
        try {
            Object v = MiniJson.parse(raw);
            if (v instanceof List) {
                for (Object o : (List<?>) v) {
                    if (o instanceof Map) out.add((Map<String, Object>) o);
                }
            }
        } catch (Exception ignored) {
            // 读不出来就当没有
        }
        return out;
    }

    /** 记一次体重。同一天再记会覆盖当天那条。 */
    public static void addWeight(Context c, double kg) {
        List<Map<String, Object>> list = loadWeights(c);
        String today = today();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (today.equals(dayOf(num(list.get(i).get("t"))))) list.remove(i);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", System.currentTimeMillis());
        m.put("kg", kg);
        list.add(0, m);
        sp(c).edit().putString(KEY_WEIGHT, MiniJson.stringify(list)).apply();
    }

    public static void deleteWeight(Context c, int index) {
        List<Map<String, Object>> list = loadWeights(c);
        if (index < 0 || index >= list.size()) return;
        list.remove(index);
        sp(c).edit().putString(KEY_WEIGHT, MiniJson.stringify(list)).apply();
    }

    /** 今天记的体重，没有就返回 null。 */
    public static Map<String, Object> weightOn(Context c, String day) {
        for (Map<String, Object> m : loadWeights(c)) {
            if (day.equals(dayOf(num(m.get("t"))))) return m;
        }
        return null;
    }

    /** 最近一次体重（不含今天也行），没有就返回 null。 */
    public static Map<String, Object> latestWeight(Context c) {
        List<Map<String, Object>> list = loadWeights(c);
        return list.isEmpty() ? null : list.get(0);
    }

    public static String today() {
        return java.time.LocalDate.now().toString();
    }

    public static String dayOf(long millis) {
        if (millis <= 0) return "";
        // LocalDate.ofInstant 是 Java 9 才有的，安卓 8.0 用不了，走 atZone
        return java.time.Instant.ofEpochMilli(millis)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .toString();
    }

    private static long num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).longValue();
        try {
            return (long) Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }
}
