package com.luoluo.health;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.luoluo.healthcore.AiClient;
import com.luoluo.healthcore.MiniJson;

import java.util.LinkedHashMap;
import java.util.Map;

/** 设置：外观、我的信息、血压、紧急联系人、AI 接口、提醒、账号。 */
public class SettingsFragment extends Fragment {

    private EditText etNickname, etHeight, etWeight, etAge, etStepGoal;
    private EditText etEmergencyName, etEmergencyPhone;
    private MaterialButtonToggleGroup toggleGender, toggleTheme, toggleFont;
    private LinearLayout swatchRow;
    private TextView tvAiStatus, tvAccount;
    private MaterialButton btnLogout;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);

        etNickname = v.findViewById(R.id.et_nickname);
        etHeight = v.findViewById(R.id.et_height);
        etWeight = v.findViewById(R.id.et_weight);
        etAge = v.findViewById(R.id.et_age);
        etStepGoal = v.findViewById(R.id.et_step_goal);
        etEmergencyName = v.findViewById(R.id.et_emergency_name);
        etEmergencyPhone = v.findViewById(R.id.et_emergency_phone);
        toggleGender = v.findViewById(R.id.toggle_gender);
        toggleTheme = v.findViewById(R.id.toggle_theme);
        toggleFont = v.findViewById(R.id.toggle_font);
        swatchRow = v.findViewById(R.id.swatch_row);
        tvAiStatus = v.findViewById(R.id.tv_ai_status);
        tvAccount = v.findViewById(R.id.tv_account);
        btnLogout = v.findViewById(R.id.btn_logout);

        loadProfile();
        loadEmergency();
        setupAppearance();

        v.findViewById(R.id.btn_save_profile).setOnClickListener(view -> saveProfile());
        v.findViewById(R.id.btn_save_emergency).setOnClickListener(view -> saveEmergency());
        v.findViewById(R.id.btn_bp).setOnClickListener(
                view -> startActivity(new Intent(requireContext(), BpActivity.class)));
        v.findViewById(R.id.btn_ai).setOnClickListener(
                view -> startActivity(new Intent(requireContext(), AiConfigActivity.class)));
        v.findViewById(R.id.btn_test_notify).setOnClickListener(view -> {
            DailyReceiver.testNow(requireContext());
            Toast.makeText(requireContext(), R.string.settings_notify_sent, Toast.LENGTH_SHORT).show();
        });
        v.findViewById(R.id.btn_battery).setOnClickListener(view -> askBattery());
        btnLogout.setOnClickListener(view -> confirmLogout());
    }

    @Override
    public void onResume() {
        super.onResume();
        onShown();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) onShown();
    }

    private void onShown() {
        if (!isAdded()) return;
        Store.applyAi(requireContext());
        refreshStatus();
    }

    // ---------- 外观 ----------

    private void setupAppearance() {
        int mode = Store.themeMode(requireContext());
        toggleTheme.check(mode == 1 ? R.id.btn_theme_dark : R.id.btn_theme_light);
        toggleTheme.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            int m = id == R.id.btn_theme_dark ? 1 : 0;
            if (m != Store.themeMode(requireContext())) {
                Store.setThemeMode(requireContext(), m);
                requireActivity().recreate();
            }
        });

        int font = Store.fontScale(requireContext());
        int fontId = font == 0 ? R.id.btn_font_s : font == 2 ? R.id.btn_font_l
                : font == 3 ? R.id.btn_font_xl : R.id.btn_font_m;
        toggleFont.check(fontId);
        toggleFont.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            int f = id == R.id.btn_font_s ? 0 : id == R.id.btn_font_l ? 2 : id == R.id.btn_font_xl ? 3 : 1;
            if (f != Store.fontScale(requireContext())) {
                Store.setFontScale(requireContext(), f);
                requireActivity().recreate();
            }
        });

        buildSwatches();
    }

    /** 六套配色的色块：外圈是该套的底色，中间是强调色，选中的描一圈边。 */
    private void buildSwatches() {
        swatchRow.removeAllViews();
        int current = Store.accent(requireContext());

        for (int i = 0; i < Appearance.SCHEME_ACCENTS.length; i++) {
            final int index = i;
            android.widget.FrameLayout sw = new android.widget.FrameLayout(requireContext());

            GradientDrawable outer = new GradientDrawable();
            outer.setShape(GradientDrawable.OVAL);
            outer.setColor(ContextCompat.getColor(requireContext(), Appearance.SCHEME_BGS[i]));
            if (i == current) {
                outer.setStroke(dp(3), Appearance.color(requireContext(), R.attr.colorOnSurface));
            }
            sw.setBackground(outer);

            View inner = new View(requireContext());
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(ContextCompat.getColor(requireContext(), Appearance.SCHEME_ACCENTS[i]));
            inner.setBackground(dot);
            sw.addView(inner, new android.widget.FrameLayout.LayoutParams(
                    dp(22), dp(22), android.view.Gravity.CENTER));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
            lp.rightMargin = dp(8);
            sw.setLayoutParams(lp);
            sw.setContentDescription(getString(Appearance.SCHEME_NAMES[i]));

            sw.setOnClickListener(v -> {
                if (index != Store.accent(requireContext())) {
                    Store.setAccent(requireContext(), index);
                    requireActivity().recreate();
                }
            });
            swatchRow.addView(sw);
        }

        TextView name = requireView().findViewById(R.id.tv_scheme_name);
        if (name != null) {
            int safe = Math.max(0, Math.min(current, Appearance.SCHEME_NAMES.length - 1));
            name.setText(getString(Appearance.SCHEME_NAMES[safe]));
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------- 我的信息 ----------

    private void loadProfile() {
        etNickname.setText(Store.nickname(requireContext()));
        String raw = Store.loadProfile(requireContext());
        if (raw == null) return;
        try {
            Map<String, Object> m = MiniJson.parseObject(raw);
            put(etHeight, m.get("height"));
            put(etWeight, m.get("weight"));
            put(etAge, m.get("age"));
            put(etStepGoal, m.get("stepGoal"));
            Object g = m.get("gender");
            if (g != null) {
                String gender = String.valueOf(g);
                if (getString(R.string.settings_gender_female).equals(gender)) {
                    toggleGender.check(R.id.btn_female);
                } else if (getString(R.string.settings_gender_male).equals(gender)) {
                    toggleGender.check(R.id.btn_male);
                }
            }
        } catch (Exception ignored) {
            // 档案读不出来就留空，让用户重填
        }
    }

    private void put(EditText e, Object v) {
        if (v != null) e.setText(String.valueOf(v));
    }

    private void saveProfile() {
        Map<String, Object> m = new LinkedHashMap<>();
        put(m, "height", etHeight);
        put(m, "weight", etWeight);
        put(m, "age", etAge);
        put(m, "stepGoal", etStepGoal);
        int checked = toggleGender.getCheckedButtonId();
        if (checked == R.id.btn_male) m.put("gender", getString(R.string.settings_gender_male));
        else if (checked == R.id.btn_female) m.put("gender", getString(R.string.settings_gender_female));

        Store.saveProfile(requireContext(), MiniJson.stringify(m));
        Store.setNickname(requireContext(), etNickname.getText().toString());
        hideKeyboard();
        Toast.makeText(requireContext(), R.string.settings_saved, Toast.LENGTH_SHORT).show();
    }

    private void put(Map<String, Object> m, String key, EditText e) {
        String s = e.getText().toString().trim();
        if (!s.isEmpty()) m.put(key, s);
    }

    // ---------- 紧急联系人 ----------

    private void loadEmergency() {
        etEmergencyName.setText(Store.emergencyName(requireContext()));
        etEmergencyPhone.setText(Store.emergencyPhone(requireContext()));
    }

    private void saveEmergency() {
        Store.setEmergency(requireContext(),
                etEmergencyName.getText().toString(),
                etEmergencyPhone.getText().toString());
        hideKeyboard();
        Toast.makeText(requireContext(), R.string.settings_saved, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        View focus = requireActivity().getCurrentFocus();
        if (focus == null) return;
        InputMethodManager imm = (InputMethodManager) requireContext()
                .getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    // ---------- 状态 ----------

    private void refreshStatus() {
        tvAiStatus.setText(Store.aiReady()
                ? getString(R.string.settings_ai_configured, AiClient.MODEL)
                : getString(R.string.settings_ai_not_configured));

        boolean logged = Store.loadSession(requireContext()) != null;
        tvAccount.setText(logged ? R.string.settings_logged_in : R.string.settings_not_logged_in);
        btnLogout.setEnabled(logged);
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_logout_title)
                .setMessage(R.string.settings_logout_msg)
                .setNegativeButton(R.string.settings_cancel, null)
                .setPositiveButton(R.string.settings_logout_confirm, (d, w) -> {
                    Store.clear(requireContext());
                    refreshStatus();
                    Toast.makeText(requireContext(), R.string.settings_logged_out, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void askBattery() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    requireContext().getSystemService(android.content.Context.POWER_SERVICE);
            if (pm != null && pm.isIgnoringBatteryOptimizations(requireContext().getPackageName())) {
                Toast.makeText(requireContext(), R.string.settings_battery_ok, Toast.LENGTH_SHORT).show();
                return;
            }
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + requireContext().getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(requireContext(), R.string.settings_battery_manual, Toast.LENGTH_LONG).show();
        }
    }
}
