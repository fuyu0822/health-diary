package com.luoluo.health;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.TextView;

/** 第一次用的开屏：几个字渐显「您的私人健康管家」，下面登录和注册两个按钮。 */
public class WelcomeActivity extends BaseActivity {

    private TextView tvTitle, tvDesc;
    private View btnLogin, btnRegister;
    private boolean launched;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        tvTitle = findViewById(R.id.tv_title);
        tvDesc = findViewById(R.id.tv_desc);
        btnLogin = findViewById(R.id.btn_login);
        btnRegister = findViewById(R.id.btn_register);

        revealTitle(getString(R.string.welcome_title));

        tvDesc.animate().alpha(1f).setStartDelay(700).setDuration(300).start();
        btnLogin.animate().alpha(1f).setStartDelay(900).setDuration(300).start();
        btnRegister.animate().alpha(1f).setStartDelay(1050).setDuration(300).start();

        btnLogin.setOnClickListener(v -> openLogin(false));
        btnRegister.setOnClickListener(v -> openLogin(true));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 登录页回来时如果已经拿到登录态，直接进首页
        if (!launched && Store.loadSession(this) != null) {
            launched = true;
            startActivity(new Intent(this, MainActivity.class));
            finish();
        }
    }

    private void openLogin(boolean register) {
        Intent i = new Intent(this, LoginActivity.class);
        i.putExtra(LoginActivity.EXTRA_REGISTER, register);
        startActivity(i);
    }

    /** 一个字一个字淡出来。 */
    private void revealTitle(String text) {
        final int base = Appearance.color(this, R.attr.colorOnSurface);
        final int r = Color.red(base), g = Color.green(base), b = Color.blue(base);

        ValueAnimator a = ValueAnimator.ofFloat(0f, text.length());
        a.setDuration(900);
        a.addUpdateListener(v -> {
            float p = (float) v.getAnimatedValue();
            SpannableString ss = new SpannableString(text);
            for (int i = 0; i < text.length(); i++) {
                float alpha = Math.max(0f, Math.min(1f, p - i));
                int c = Color.argb((int) (255 * alpha), r, g, b);
                ss.setSpan(new ForegroundColorSpan(c), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            tvTitle.setText(ss);
        });
        a.start();
    }
}
