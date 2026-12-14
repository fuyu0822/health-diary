package com.luoluo.healthcore;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 走 OpenAI 兼容接口的对话客户端，给简报和聊天用。 */
public class AiClient {

    /** 运行时由 App 注入，源码里不写死任何密钥。 */
    public static String ENDPOINT = "https://api.dzzi.ai/v1/chat/completions";
    public static String KEY = "";
    public static String MODEL = "[按次]gemini-3.8-flash";

    public static String chat(List<Map<String, String>> messages, int maxTokens) throws Exception {
        return chatWith(ENDPOINT, KEY, MODEL, messages, maxTokens);
    }

    /** 用指定的地址、密钥、模型发一轮对话，测试配置时用。 */
    public static String chatWith(String endpoint, String key, String model,
                                  List<Map<String, String>> messages, int maxTokens) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("max_tokens", maxTokens);
        body.put("temperature", 0.7);

        String json = MiniJson.stringify(body);
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("Authorization", "Bearer " + key);

        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        c.setRequestProperty("Content-Length", String.valueOf(bytes.length));
        OutputStream out = c.getOutputStream();
        out.write(bytes);
        out.flush();
        out.close();

        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String resp = readAll(in);
        if (code >= 400) throw new Exception("AI 接口 " + code + "：" + head(resp));

        Map<String, Object> root = MiniJson.parseObject(resp);
        Object choices = root.get("choices");
        if (!(choices instanceof List) || ((List<?>) choices).isEmpty()) {
            throw new Exception("AI 没回话：" + head(resp));
        }
        Object first = ((List<?>) choices).get(0);
        if (!(first instanceof Map)) throw new Exception("AI 返回格式不对");
        Object msg = ((Map<?, ?>) first).get("message");
        if (!(msg instanceof Map)) throw new Exception("AI 返回格式不对");
        Object content = ((Map<?, ?>) msg).get("content");
        if (content == null) {
            // 有些模型走 reasoning_content
            Object rc = ((Map<?, ?>) msg).get("reasoning_content");
            if (rc != null) return String.valueOf(rc);
            throw new Exception("AI 返回是空的");
        }
        return String.valueOf(content);
    }

    /** 拉模型列表：GET {根路径}/models，兼容 data 数组和裸数组两种返回。 */
    public static List<String> listModels(String endpoint, String key) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(modelsUrl(endpoint)).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("Authorization", "Bearer " + key);
        c.setRequestProperty("Accept", "application/json");

        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String resp = readAll(in);
        if (code >= 400) throw new Exception("接口 " + code + "：" + head(resp));

        List<String> out = new ArrayList<>();
        Object root = MiniJson.parse(resp);
        Object data = root instanceof Map ? ((Map<?, ?>) root).get("data") : root;
        if (data instanceof List) {
            for (Object o : (List<?>) data) {
                if (o instanceof Map) {
                    Object id = ((Map<?, ?>) o).get("id");
                    if (id != null && !String.valueOf(id).isEmpty()) out.add(String.valueOf(id));
                } else if (o instanceof String && !((String) o).isEmpty()) {
                    out.add((String) o);
                }
            }
        }
        return out;
    }

    /** 把对话地址换成模型列表地址。填的是 /v1/chat/completions 就换成 /v1/models。 */
    public static String modelsUrl(String endpoint) {
        String e = endpoint.trim();
        while (e.endsWith("/")) e = e.substring(0, e.length() - 1);
        String lower = e.toLowerCase();
        if (lower.endsWith("/chat/completions")) {
            return e.substring(0, e.length() - "/chat/completions".length()) + "/models";
        }
        if (lower.endsWith("/completions")) {
            return e.substring(0, e.length() - "/completions".length()) + "/models";
        }
        if (lower.endsWith("/models")) return e;
        return e + "/models";
    }

    public static Map<String, String> sys(String text) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("role", "system");
        m.put("content", text);
        return m;
    }

    public static Map<String, String> user(String text) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("role", "user");
        m.put("content", text);
        return m;
    }

    public static Map<String, String> assistant(String text) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("role", "assistant");
        m.put("content", text);
        return m;
    }

    public static List<Map<String, String>> msgs(Map<String, String>... items) {
        List<Map<String, String>> list = new ArrayList<>();
        for (Map<String, String> m : items) list.add(m);
        return list;
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) buf.write(b, 0, n);
        in.close();
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String head(String s) {
        return s == null ? "" : (s.length() > 160 ? s.substring(0, 160) : s);
    }
}
