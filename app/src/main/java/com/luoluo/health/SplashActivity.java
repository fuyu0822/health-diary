package com.luoluo.health;

import android.content.Intent;
import android.os.Bundle;

import java.time.LocalDate;

/** 开屏：第一次用先去欢迎页，否则播 2.5 秒动画再进首页。 */
public class SplashActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Store.isFirstRun(this)) {
            Store.setFirstRun(this, false);
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_splash);
        SplashView splash = findViewById(R.id.splash);

        LocalDate today = LocalDate.now();
        String nick = Store.nickname(this);
        String welcome = nick.isEmpty()
                ? getString(R.string.splash_welcome_plain)
                : getString(R.string.splash_welcome, nick);
        String footer = (today.getMonthValue() + "月" + today.getDayOfMonth() + "日")
                + " · " + welcome;

        splash.setTexts(
                getString(R.string.app_name),
                getString(R.string.splash_subtitle),
                footer,
                new String[]{
                        getString(R.string.label_sleep),
                        getString(R.string.home_steps_title),
                        getString(R.string.home_hr_title),
                        getString(R.string.home_spo2_title),
                        getString(R.string.home_stress_title)
                });

        splash.play(() -> {
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }
}
