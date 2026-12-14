package com.luoluo.healthcore;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 在电脑上跑一圈：登录取数，验证 RC4 和签名。 */
public class TestMain {

    public static void main(String[] args) throws Exception {
        String userId = null, passToken = null, key = "steps", start = null, end = null;
        for (int i = 0; i < args.length - 1; i++) {
            switch (args[i]) {
                case "--user": userId = args[++i]; break;
                case "--token": passToken = args[++i]; break;
                case "--key": key = args[++i]; break;
                case "--start": start = args[++i]; break;
                case "--end": end = args[++i]; break;
                default: break;
            }
        }
        if (userId == null || passToken == null) {
            System.out.println("用法: java TestMain --user <userId> --token <passToken> [--key steps] [--start 2026-12-13] [--end 2026-12-14]");
            return;
        }
        if (end == null) end = LocalDate.now().toString();
        if (start == null) start = LocalDate.now().minusDays(1).toString();

        MiApiCore api = new MiApiCore(userId, passToken);
        System.out.println("登录中…");
        api.login();
        System.out.println("登录成功 userId=" + api.userId + " region=" + api.getRegion());
        System.out.println("Cookie 长度=" + String.valueOf(api.exportSession().get("cookies")).length());

        System.out.println("拉 " + key + " " + start + " ~ " + end + " …");
        List<Map<String, Object>> items = api.fetchKey(key, start, end);
        System.out.println("拿到 " + items.size() + " 条");
        for (int i = 0; i < Math.min(items.size(), 5); i++) {
            System.out.println("  " + MiniJson.stringify(items.get(i)));
        }
    }
}
