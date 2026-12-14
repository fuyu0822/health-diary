package com.luoluo.health;

import android.os.Build;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.LinkedHashMap;
import java.util.Map;

/** 底部三个 Tab 的宿主：今天、问身体、设置。 */
public class MainActivity extends BaseActivity {

    private static final String STATE_TAB = "tab";

    private final Map<Integer, String> tags = new LinkedHashMap<>();
    private BottomNavigationView nav;
    private int currentTab = R.id.nav_home;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Store.applyAi(this);
        setContentView(R.layout.activity_main);

        tags.put(R.id.nav_home, "tab_home");
        tags.put(R.id.nav_diet, "tab_diet");
        tags.put(R.id.nav_chat, "tab_chat");
        tags.put(R.id.nav_settings, "tab_settings");

        nav = findViewById(R.id.bottom_nav);
        nav.setOnItemSelectedListener(item -> {
            show(item.getItemId());
            return true;
        });

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(STATE_TAB, R.id.nav_home);
        }
        nav.setSelectedItemId(currentTab);

        DailyReceiver.schedule(this);
        if (Build.VERSION.SDK_INT >= 33) {
            // SDK 32 的 Manifest 里还没有这个常量，只能写字符串
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab);
    }

    /** 切到指定 Tab。Tab 内容直接换，不加动画：老人看东西，晃一下反而找不到。 */
    public void openTab(int tabId) {
        nav.setSelectedItemId(tabId);
    }

    private void show(int tabId) {
        Fragment target = fragmentOf(tabId);
        FragmentTransaction t = getSupportFragmentManager().beginTransaction();
        for (Map.Entry<Integer, String> e : tags.entrySet()) {
            Fragment f = getSupportFragmentManager().findFragmentByTag(e.getValue());
            if (f != null && f != target && !f.isHidden()) t.hide(f);
        }
        if (target.isAdded()) {
            t.show(target);
        } else {
            t.add(R.id.nav_host, target, tags.get(tabId));
        }
        t.commit();
        currentTab = tabId;
    }

    private Fragment fragmentOf(int tabId) {
        String tag = tags.get(tabId);
        Fragment f = getSupportFragmentManager().findFragmentByTag(tag);
        if (f != null) return f;
        if (tabId == R.id.nav_diet) return new DietFragment();
        if (tabId == R.id.nav_chat) return new ChatFragment();
        if (tabId == R.id.nav_settings) return new SettingsFragment();
        return new HomeFragment();
    }

    @Override
    public void onBackPressed() {
        // 不在首页时，返回键先回首页，而不是直接退出
        if (currentTab != R.id.nav_home) {
            nav.setSelectedItemId(R.id.nav_home);
            return;
        }
        super.onBackPressed();
    }
}
