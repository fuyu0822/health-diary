package com.luoluo.health;

import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ProgressBar;
import android.widget.Toast;

import com.google.android.material.appbar.MaterialToolbar;
import com.luoluo.healthcore.MiniJson;

import java.util.LinkedHashMap;
import java.util.Map;

/** 开一个网页让用户登一次小米账号，登完把登录态取回来。顶部有返回键。 */
public class LoginActivity extends BaseActivity {

    public static final String EXTRA_REGISTER = "register";

    private static final String LOGIN_URL = "https://account.xiaomi.com/";
    private static final String REGISTER_URL = "https://account.xiaomi.com/pass/register";

    private WebView web;
    private ProgressBar progress;
    private boolean grabbed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        progress = findViewById(R.id.progress);
        web = findViewById(R.id.web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUserAgentString(s.getUserAgentString());
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progress.setVisibility(View.GONE);
                // 别在页面回调里直接读 cookie，先让主线程缓一下再查
                view.postDelayed(LoginActivity.this::tryGrab, 600);
            }
        });

        boolean register = getIntent().getBooleanExtra(EXTRA_REGISTER, false);
        web.loadUrl(register ? REGISTER_URL : LOGIN_URL);
    }

    /** 每次页面加载完都看一眼 cookie，拿到 passToken 就收工。 */
    private void tryGrab() {
        if (grabbed) return;
        String ck = CookieManager.getInstance().getCookie("https://account.xiaomi.com");
        if (ck == null) return;
        String passToken = pick(ck, "passToken");
        String userId = pick(ck, "userId");
        if (passToken == null || userId == null) return;
        grabbed = true;

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", userId);
        m.put("passToken", passToken);
        m.put("cookies", "");
        m.put("ssecurity", "");
        m.put("region", "cn");
        Store.saveSession(this, MiniJson.stringify(m));

        Toast.makeText(this, R.string.login_done, Toast.LENGTH_SHORT).show();
        finish();
    }

    private static String pick(String cookie, String key) {
        for (String part : cookie.split(";")) {
            String t = part.trim();
            if (t.startsWith(key + "=")) {
                String v = t.substring(key.length() + 1);
                return v.isEmpty() ? null : v;
            }
        }
        return null;
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
