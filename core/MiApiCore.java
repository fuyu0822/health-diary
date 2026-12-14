package com.luoluo.healthcore;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 小米健康云的数据层。纯 JDK，不依赖 Android，方便先在电脑上验证。
 * 登录只认 userId + passToken，其余靠 ssecurity 签名 + RC4。
 */
public class MiApiCore {

    public static final String LOGIN_URL =
            "https://account.xiaomi.com/pass/serviceLogin?_json=true&sid=miothealth";
    private static final String START = "&&&START&&&";

    public String userId;
    public String passToken;
    private byte[] ssecurity = new byte[0];
    private String cookies = "";
    private String region = "cn";
    private final SecureRandom random = new SecureRandom();

    public MiApiCore() {}

    public MiApiCore(String userId, String passToken) {
        this.userId = userId;
        this.passToken = passToken;
    }

    public boolean isReady() {
        return ssecurity.length > 0 && cookies != null && !cookies.isEmpty();
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region == null || region.isEmpty() ? "cn" : region;
    }

    private String baseUrl() {
        return region.equals("cn") || region.isEmpty()
                ? "https://hlth.io.mi.com"
                : "https://" + region + ".hlth.io.mi.com";
    }

    // ---------- 登录 ----------

    public void login() throws Exception {
        if (userId == null || passToken == null) throw new Exception("缺少 userId 或 passToken");

        String body = httpGet(LOGIN_URL, "userId=" + userId + "; passToken=" + passToken, false);
        if (body.startsWith("\uFEFF")) body = body.substring(1);
        if (!body.startsWith(START)) throw new Exception("登录响应不对：" + head(body));
        String json = body.substring(START.length());

        Map<String, Object> m = MiniJson.parseObject(json);
        Object pt = m.get("passToken");
        Object uid = m.get("userId");
        Object ss = m.get("ssecurity");
        Object loc = m.get("location");
        String code = String.valueOf(m.get("code"));
        if (pt == null || uid == null || ss == null || loc == null) {
            throw new Exception("登录没拿到登录态，code=" + code + " desc=" + m.get("desc"));
        }
        this.passToken = String.valueOf(pt);
        this.userId = String.valueOf(uid);
        this.ssecurity = Base64.getDecoder().decode(String.valueOf(ss));

        String redirect = httpGetRaw(String.valueOf(loc), null, false);
        this.cookies = redirect == null ? "" : redirect;
        if (cookies == null || cookies.isEmpty()) throw new Exception("拿不到业务 cookie");
    }

    /** 拿上一份可复用的登录态，返回 {userId, passToken, cookies, ssecurity}。 */
    public Map<String, Object> exportSession() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", userId);
        m.put("passToken", passToken);
        m.put("cookies", cookies);
        m.put("ssecurity", Base64.getEncoder().encodeToString(ssecurity));
        m.put("region", region);
        return m;
    }

    /** 用缓存恢复，省掉一次登录请求。 */
    public static MiApiCore fromSession(Map<String, Object> m) {
        MiApiCore c = new MiApiCore(String.valueOf(m.get("userId")), String.valueOf(m.get("passToken")));
        c.cookies = String.valueOf(m.get("cookies"));
        c.ssecurity = Base64.getDecoder().decode(String.valueOf(m.get("ssecurity")));
        Object r = m.get("region");
        if (r != null) c.setRegion(String.valueOf(r));
        return c;
    }

    // ---------- 请求 ----------

    public Map<String, Object> request(String apiPath, Map<String, Object> payload) throws Exception {
        if (!isReady()) throw new Exception("还没登录");

        Map<String, String> form = new LinkedHashMap<>();
        form.put("data", MiniJson.stringify(payload));

        byte[] nonce = genNonce();
        byte[] signedNonce = sha256(concat(ssecurity, nonce));

        form.put("rc4_hash__", signature("POST", apiPath, form, signedNonce));

        Map<String, String> encrypted = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : form.entrySet()) {
            byte[] enc = rc4(signedNonce, e.getValue().getBytes(StandardCharsets.UTF_8));
            encrypted.put(e.getKey(), Base64.getEncoder().encodeToString(enc));
        }
        encrypted.put("signature", signature("POST", apiPath, encrypted, signedNonce));
        encrypted.put("_nonce", Base64.getEncoder().encodeToString(nonce));

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : encrypted.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8"))
              .append('=')
              .append(URLEncoder.encode(e.getValue(), "UTF-8"));
        }

        String resp = httpPostForm(baseUrl() + apiPath, sb.toString(), cookies);
        byte[] plain = rc4(signedNonce, Base64.getDecoder().decode(resp.trim()));
        Map<String, Object> body = MiniJson.parseObject(new String(plain, StandardCharsets.UTF_8));

        Object codeObj = body.get("code");
        int code = codeObj == null ? -1 : (int) toLong(codeObj);
        if (code != 0) {
            throw new Exception("小米接口报错 code=" + code + " msg=" + body.get("message"));
        }
        Object result = body.get("result");
        if (result instanceof Map) {
            //noinspection unchecked
            return (Map<String, Object>) result;
        }
        return new LinkedHashMap<>();
    }

    /** 拉一段日期的某类数据，自动翻页。 */
    public List<Map<String, Object>> fetchKey(String key, String startDate, String endDate) throws Exception {
        long[] range = dateRange(startDate, endDate);
        List<Map<String, Object>> items = new ArrayList<>();
        String nextKey = null;
        for (int page = 0; page < 200; page++) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("start_time", range[0]);
            payload.put("end_time", range[1]);
            payload.put("key", key);
            if (nextKey != null) payload.put("next_key", nextKey);

            Map<String, Object> result = request("/app/v1/data/get_fitness_data_by_time", payload);
            Object list = result.get("data_list");
            if (list instanceof List) {
                for (Object o : (List<?>) list) {
                    if (o instanceof Map) {
                        //noinspection unchecked
                        items.add((Map<String, Object>) o);
                    }
                }
            }
            Object more = result.get("has_more");
            Object nk = result.get("next_key");
            if (more == null || !Boolean.parseBoolean(String.valueOf(more)) || nk == null) break;
            nextKey = String.valueOf(nk);
        }
        return items;
    }

    // ---------- 时间 ----------

    private static long[] dateRange(String startDate, String endDate) {
        java.time.ZoneOffset cn = java.time.ZoneOffset.ofHours(8);
        java.time.LocalDate start = java.time.LocalDate.parse(startDate);
        java.time.LocalDate end = java.time.LocalDate.parse(endDate);
        long s = start.atStartOfDay().toEpochSecond(cn);
        long e = end.atTime(23, 59, 59).toEpochSecond(cn);
        return new long[]{s, e};
    }

    // ---------- 加密 ----------

    static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    static String b64(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    public byte[] genNonce() {
        byte[] raw = new byte[12];
        random.nextBytes(raw);
        long minute = System.currentTimeMillis() / 60000L;
        raw[8] = (byte) ((minute >> 24) & 0xFF);
        raw[9] = (byte) ((minute >> 16) & 0xFF);
        raw[10] = (byte) ((minute >> 8) & 0xFF);
        raw[11] = (byte) (minute & 0xFF);
        for (int i = 0; i < 8; i++) {
            if (raw[i] < 0) raw[i] = (byte) (raw[i] & 0xFF);
        }
        return raw;
    }

    static String signature(String method, String path, Map<String, String> values, byte[] signedNonce)
            throws Exception {
        String base = method + "&" + path + "&data=" + values.get("data");
        if (values.containsKey("rc4_hash__")) {
            base += "&rc4_hash__=" + values.get("rc4_hash__");
        }
        base += "&" + b64(signedNonce);
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(base.getBytes(StandardCharsets.UTF_8));
        return b64(digest);
    }

    static byte[] rc4(byte[] key, byte[] data) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (key[i % key.length] & 0xFF)) & 0xFF;
            int t = s[i];
            s[i] = s[j];
            s[j] = t;
        }
        int i = 0;
        j = 0;
        for (int k = 0; k < 1024; k++) {
            i = (i + 1) & 0xFF;
            j = (j + s[i]) & 0xFF;
            int t = s[i];
            s[i] = s[j];
            s[j] = t;
        }
        byte[] out = new byte[data.length];
        for (int k = 0; k < data.length; k++) {
            i = (i + 1) & 0xFF;
            j = (j + s[i]) & 0xFF;
            int t = s[i];
            s[i] = s[j];
            s[j] = t;
            out[k] = (byte) (data[k] ^ s[(s[i] + s[j]) & 0xFF]);
        }
        return out;
    }

    // ---------- HTTP ----------

    private static String httpGet(String url, String cookie, boolean redirect) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("GET");
        c.setInstanceFollowRedirects(redirect);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        if (cookie != null) c.setRequestProperty("Cookie", cookie);
        InputStream in = c.getInputStream();
        return readAll(in);
    }

    /** 拿 302 的 set-cookie，拼成后面要带的 Cookie 头。 */
    private static String httpGetRaw(String url, String cookie, boolean redirect) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("GET");
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        if (cookie != null) c.setRequestProperty("Cookie", cookie);
        c.getResponseCode();
        Map<String, List<String>> headers = c.getHeaderFields();
        List<String> jar = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : headers.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase("Set-Cookie")) {
                for (String v : e.getValue()) {
                    jar.add(v.split(";", 2)[0]);
                }
            }
        }
        return String.join("; ", jar);
    }

    private static String httpPostForm(String url, String body, String cookie) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        if (cookie != null) c.setRequestProperty("Cookie", cookie);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        c.setRequestProperty("Content-Length", String.valueOf(bytes.length));
        OutputStream out = c.getOutputStream();
        out.write(bytes);
        out.flush();
        out.close();
        int code = c.getResponseCode();
        if (code >= 400) {
            InputStream es = c.getErrorStream();
            throw new Exception("HTTP " + code + " " + (es == null ? "" : readAll(es)));
        }
        return readAll(c.getInputStream());
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) buf.write(b, 0, n);
        in.close();
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String head(String s) {
        return s.length() > 120 ? s.substring(0, 120) : s;
    }

    static long toLong(Object o) {
        if (o instanceof Number) return ((Number) o).longValue();
        return Long.parseLong(String.valueOf(o));
    }

    private static final String UA =
            "MiFit/6.0.0 (Android 12; zh_CN)";
}
