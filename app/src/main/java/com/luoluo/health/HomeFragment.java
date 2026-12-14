package com.luoluo.health;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.luoluo.healthcore.AiClient;
import com.luoluo.healthcore.MiApiCore;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/** 首页：AI 简报 + 昨晚睡眠 + 四张数据卡 + 近 7 天趋势 + 血压 + 紧急呼叫。 */
public class HomeFragment extends Fragment {

    private SwipeRefreshLayout swipe;
    private TextView tvDate, tvBrief, tvErrorMsg, tvUpdated;
    private View cardLogin, cardError, groupData, progress;

    private TextView tvSleepTitle, chipSleep, tvSleepH, tvSleepM, tvSleepScore, tvSleepEmpty;
    private View rowSleepValue, stageBar, stageLegend;

    private View rowStepsValue, rowHrValue, rowSpo2Value, rowStressValue;
    private TextView tvSteps, tvStepsSub, tvStepsEmpty;
    private TextView tvHr, tvHrSub, tvHrEmpty;
    private TextView tvSpo2, tvSpo2Sub, tvSpo2Empty;
    private TextView tvStress, tvStressSub, tvStressEmpty;
    private LinearProgressIndicator stepsProgress;

    private MaterialButtonToggleGroup toggleTrend;
    private BarChartView chart;
    private TextView tvTrendSub;

    private View rowBpValue;
    private TextView tvBpValue, tvBpSub;
    private MaterialButton btnEmergency;

    private View rowWeightValue, rowWeightInput;
    private TextView tvWeight, tvWeightSub;
    private com.google.android.material.textfield.TextInputLayout tilWeight;
    private android.widget.EditText etWeight;

    private HealthRepo.Series series;
    private int trendKind; // 0 睡眠 1 步数 2 心率

    private boolean loading;
    private boolean loaded;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);

        swipe = v.findViewById(R.id.swipe);
        tvDate = v.findViewById(R.id.tv_date);
        tvBrief = v.findViewById(R.id.tv_brief);
        tvErrorMsg = v.findViewById(R.id.tv_error_msg);
        tvUpdated = v.findViewById(R.id.tv_updated);
        cardLogin = v.findViewById(R.id.card_login);
        cardError = v.findViewById(R.id.card_error);
        groupData = v.findViewById(R.id.group_data);
        progress = v.findViewById(R.id.progress);

        tvSleepTitle = v.findViewById(R.id.tv_sleep_title);
        chipSleep = v.findViewById(R.id.chip_sleep);
        tvSleepH = v.findViewById(R.id.tv_sleep_h);
        tvSleepM = v.findViewById(R.id.tv_sleep_m);
        tvSleepScore = v.findViewById(R.id.tv_sleep_score);
        tvSleepEmpty = v.findViewById(R.id.tv_sleep_empty);
        rowSleepValue = v.findViewById(R.id.row_sleep_value);
        stageBar = v.findViewById(R.id.stage_bar);
        stageLegend = v.findViewById(R.id.stage_legend);

        rowStepsValue = v.findViewById(R.id.row_steps_value);
        tvSteps = v.findViewById(R.id.tv_steps);
        tvStepsSub = v.findViewById(R.id.tv_steps_sub);
        tvStepsEmpty = v.findViewById(R.id.tv_steps_empty);
        stepsProgress = v.findViewById(R.id.steps_progress);

        rowHrValue = v.findViewById(R.id.row_hr_value);
        tvHr = v.findViewById(R.id.tv_hr);
        tvHrSub = v.findViewById(R.id.tv_hr_sub);
        tvHrEmpty = v.findViewById(R.id.tv_hr_empty);

        rowSpo2Value = v.findViewById(R.id.row_spo2_value);
        tvSpo2 = v.findViewById(R.id.tv_spo2);
        tvSpo2Sub = v.findViewById(R.id.tv_spo2_sub);
        tvSpo2Empty = v.findViewById(R.id.tv_spo2_empty);

        rowStressValue = v.findViewById(R.id.row_stress_value);
        tvStress = v.findViewById(R.id.tv_stress);
        tvStressSub = v.findViewById(R.id.tv_stress_sub);
        tvStressEmpty = v.findViewById(R.id.tv_stress_empty);

        toggleTrend = v.findViewById(R.id.toggle_trend);
        chart = v.findViewById(R.id.chart);
        tvTrendSub = v.findViewById(R.id.tv_trend_sub);

        rowBpValue = v.findViewById(R.id.row_bp_value);
        tvBpValue = v.findViewById(R.id.tv_bp_value);
        tvBpSub = v.findViewById(R.id.tv_bp_sub);
        btnEmergency = v.findViewById(R.id.btn_emergency);

        rowWeightValue = v.findViewById(R.id.row_weight_value);
        rowWeightInput = v.findViewById(R.id.row_weight_input);
        tvWeight = v.findViewById(R.id.tv_weight);
        tvWeightSub = v.findViewById(R.id.tv_weight_sub);
        tilWeight = v.findViewById(R.id.til_weight);
        etWeight = v.findViewById(R.id.et_weight);
        v.findViewById(R.id.btn_weight_save).setOnClickListener(view -> saveWeight());
        v.findViewById(R.id.btn_weight_history).setOnClickListener(
                view -> startActivity(new Intent(requireContext(), WeightActivity.class)));

        tvDate.setText(todayLabel());

        swipe.setColorSchemeColors(Appearance.color(requireContext(), R.attr.colorPrimary));
        swipe.setOnRefreshListener(this::refresh);
        v.findViewById(R.id.btn_refresh).setOnClickListener(view -> refresh());
        v.findViewById(R.id.btn_retry).setOnClickListener(view -> refresh());
        v.findViewById(R.id.btn_login).setOnClickListener(
                view -> startActivity(new Intent(requireContext(), LoginActivity.class)));
        v.findViewById(R.id.btn_bp).setOnClickListener(
                view -> startActivity(new Intent(requireContext(), BpActivity.class)));

        toggleTrend.check(R.id.btn_trend_sleep);
        toggleTrend.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            trendKind = checkedId == R.id.btn_trend_steps ? 1
                    : checkedId == R.id.btn_trend_hr ? 2 : 0;
            renderTrend();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        onShown();
    }

    /** 底部 Tab 是 hide/show 切的不是生命周期切，所以切回来要自己刷新。 */
    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) onShown();
    }

    private void onShown() {
        if (!isAdded()) return;
        Store.applyAi(requireContext());
        renderBp();
        renderWeight();
        renderEmergency();
        if (Store.loadSession(requireContext()) == null) {
            showLogin();
            return;
        }
        // 刚登录完回到首页，或者第一次进来，都要拉一次
        if (!loaded && !loading) refresh();
    }

    private void refresh() {
        if (loading || !isAdded()) return;
        if (Store.loadSession(requireContext()) == null) {
            showLogin();
            return;
        }
        loading = true;
        swipe.setRefreshing(true);
        if (!loaded) progress.setVisibility(View.VISIBLE);

        new Thread(() -> {
            try {
                Context ctx = requireContext().getApplicationContext();
                MiApiCore api = HealthRepo.api(ctx);
                HealthRepo.Day d = HealthRepo.load(api, LocalDate.now().minusDays(13), LocalDate.now());
                HealthRepo.Series s = HealthRepo.loadSeries(api, LocalDate.now());
                String brief = briefFor(ctx, d);
                post(() -> {
                    loading = false;
                    loaded = true;
                    series = s;
                    render(d, brief);
                });
            } catch (Exception e) {
                String msg = HealthRepo.shortMsg(e);
                post(() -> {
                    loading = false;
                    showError(msg);
                });
            }
        }).start();
    }

    /** 当天只让 AI 写一次，写不出来就退回本地拼的那几句。 */
    private String briefFor(Context ctx, HealthRepo.Day d) {
        String today = LocalDate.now().toString();
        String cached = Store.loadBrief(ctx, today);
        if (cached != null) return cached;
        if (!d.any()) return getString(R.string.home_no_data);

        if (Store.aiReady()) {
            try {
                String sys = "你是一个陪长辈看身体的助手。现在是：" + HealthRepo.nowText() + "。\n"
                        + "每天早上一份简报，说三句以内的白话，"
                        + "先说昨天睡得怎么样，再说动得多不多，最后给一句实在的提醒。"
                        + "不吓人、不用专业词、不用 markdown、不列条目。\n"
                        + "对方情况：" + Store.profileText(ctx);
                String answer = AiClient.chat(
                        AiClient.msgs(AiClient.sys(sys), AiClient.user(dataText(d))), 400);
                if (answer != null && answer.trim().length() > 8) {
                    String text = answer.trim();
                    Store.saveBrief(ctx, today, text);
                    return text;
                }
            } catch (Exception ignored) {
                // 掉到下面的本地文案
            }
        }
        return localBrief(d);
    }

    private String dataText(HealthRepo.Day d) {
        StringBuilder sb = new StringBuilder();
        if (d.hasSleep()) {
            sb.append("睡眠：").append(HealthRepo.whenLabel(d.sleepDay)).append("睡了")
                    .append(d.sleepMinutes / 60).append("小时").append(d.sleepMinutes % 60).append("分");
            if (d.sleepScore > 0) sb.append("，睡眠分").append(d.sleepScore);
            sb.append("\n");
        }
        if (d.hasSteps()) {
            sb.append("步数：").append(HealthRepo.whenLabel(d.stepsDay))
                    .append("走了").append(d.steps).append("步\n");
        }
        if (d.hasHr()) {
            sb.append("心率：平均").append(d.hrAvg).append("，最高").append(d.hrMax).append("\n");
        }
        if (d.hasSpo2()) sb.append("血氧：").append(d.spo2).append("%\n");
        if (d.hasStress()) sb.append("压力：").append(d.stress).append("分\n");
        return sb.toString();
    }

    private String localBrief(HealthRepo.Day d) {
        StringBuilder sb = new StringBuilder();
        if (d.hasSleep()) {
            sb.append("昨晚睡了 ").append(d.sleepMinutes / 60).append(" 小时 ")
                    .append(d.sleepMinutes % 60).append(" 分。");
        }
        if (d.hasSteps()) {
            sb.append(HealthRepo.whenLabel(d.stepsDay)).append("走了 ").append(d.steps).append(" 步。");
        }
        if (d.hasHr()) {
            sb.append("心率平均 ").append(d.hrAvg).append("，最高 ").append(d.hrMax).append("。");
        }
        if (sb.length() == 0) return getString(R.string.home_no_data);
        return sb.toString();
    }

    private void render(HealthRepo.Day d, String brief) {
        if (!isAdded()) return;
        swipe.setRefreshing(false);
        progress.setVisibility(View.GONE);
        cardLogin.setVisibility(View.GONE);
        cardError.setVisibility(View.GONE);
        groupData.setVisibility(View.VISIBLE);

        tvBrief.setText(brief);
        renderSleep(d);
        renderSteps(d);
        renderHr(d);
        renderSpo2(d);
        renderStress(d);
        renderTrend();
        renderBp();
        renderWeight();
        renderEmergency();
        tvUpdated.setText(getString(R.string.home_updated,
                java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))));
    }

    private void renderSleep(HealthRepo.Day d) {
        if (!d.hasSleep()) {
            rowSleepValue.setVisibility(View.GONE);
            chipSleep.setVisibility(View.GONE);
            stageBar.setVisibility(View.GONE);
            stageLegend.setVisibility(View.GONE);
            tvSleepScore.setVisibility(View.GONE);
            tvSleepEmpty.setVisibility(View.VISIBLE);
            tvSleepTitle.setText(R.string.home_sleep_title);
            return;
        }

        tvSleepEmpty.setVisibility(View.GONE);
        rowSleepValue.setVisibility(View.VISIBLE);
        tvSleepH.setText(String.valueOf(d.sleepMinutes / 60));
        tvSleepM.setText(String.valueOf(d.sleepMinutes % 60));

        String when = HealthRepo.whenLabel(d.sleepDay);
        boolean recent = "今天".equals(when) || "昨天".equals(when);
        tvSleepTitle.setText(recent ? getString(R.string.home_sleep_title) : when + " 那晚");

        if (d.sleepScore > 0) {
            tvSleepScore.setVisibility(View.VISIBLE);
            tvSleepScore.setText(getString(R.string.home_sleep_score, d.sleepScore));
        } else {
            tvSleepScore.setVisibility(View.GONE);
        }

        // 状态标签：只在真的偏短时才用暖色
        chipSleep.setVisibility(View.VISIBLE);
        if (d.sleepMinutes < 420) {
            chipSleep.setText(d.sleepMinutes < 300 ? R.string.home_sleep_short : R.string.home_sleep_almost);
            chipSleep.setTextColor(Appearance.color(requireContext(), R.attr.colorWarn));
            chipSleep.setBackgroundResource(R.drawable.bg_chip_warn);
        } else {
            chipSleep.setText(R.string.home_sleep_ok);
            chipSleep.setTextColor(Appearance.color(requireContext(), R.attr.colorGood));
            chipSleep.setBackgroundResource(R.drawable.bg_chip_good);
        }

        long total = d.stageTotal();
        if (total <= 0) {
            stageBar.setVisibility(View.GONE);
            stageLegend.setVisibility(View.GONE);
            return;
        }
        LinearLayout bar = (LinearLayout) stageBar;
        bar.removeAllViews();
        addStage(bar, d.stageDeep(), total, R.color.stage_deep);
        addStage(bar, d.stageLight(), total, R.color.stage_light);
        addStage(bar, d.stageRem(), total, R.color.stage_rem);
        addStage(bar, d.stageAwake(), total, R.color.stage_awake);
        bar.setClipToOutline(true);
        bar.setVisibility(View.VISIBLE);
        stageLegend.setVisibility(View.VISIBLE);
    }

    private void addStage(LinearLayout bar, long minutes, long total, int colorRes) {
        if (minutes <= 0) return;
        View seg = new View(requireContext());
        seg.setBackgroundColor(ContextCompat.getColor(requireContext(), colorRes));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, (float) minutes / total);
        bar.addView(seg, lp);
    }

    private void renderSteps(HealthRepo.Day d) {
        if (!d.hasSteps()) {
            rowStepsValue.setVisibility(View.GONE);
            stepsProgress.setVisibility(View.GONE);
            tvStepsSub.setVisibility(View.GONE);
            tvStepsEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvStepsEmpty.setVisibility(View.GONE);
        rowStepsValue.setVisibility(View.VISIBLE);
        stepsProgress.setVisibility(View.VISIBLE);
        tvStepsSub.setVisibility(View.VISIBLE);

        tvSteps.setText(String.format(Locale.CHINA, "%,d", d.steps));

        long goal = Store.stepGoal(requireContext());
        stepsProgress.setProgress((int) Math.min(100, d.steps * 100 / goal));

        StringBuilder sub = new StringBuilder(HealthRepo.whenLabel(d.stepsDay));
        if (d.distance > 50) {
            sub.append(" · ").append(String.format(Locale.CHINA, "%.1f", d.distance / 1000.0))
                    .append(" ").append(getString(R.string.home_unit_km));
        }
        sub.append("\n");
        sub.append(d.steps >= goal
                ? getString(R.string.home_goal_reached)
                : getString(R.string.home_goal_left, goal - d.steps));
        tvStepsSub.setText(sub.toString());
    }

    private void renderHr(HealthRepo.Day d) {
        if (!d.hasHr()) {
            rowHrValue.setVisibility(View.GONE);
            tvHrSub.setVisibility(View.GONE);
            tvHrEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvHrEmpty.setVisibility(View.GONE);
        rowHrValue.setVisibility(View.VISIBLE);
        tvHrSub.setVisibility(View.VISIBLE);

        tvHr.setText(String.valueOf(d.hrAvg));
        tvHrSub.setText(d.hrLast > 0
                ? getString(R.string.home_hr_detail_last, d.hrAvg, d.hrMax, d.hrLast)
                : getString(R.string.home_hr_detail, d.hrAvg, d.hrMax));
    }

    private void renderSpo2(HealthRepo.Day d) {
        if (!d.hasSpo2()) {
            rowSpo2Value.setVisibility(View.GONE);
            tvSpo2Sub.setVisibility(View.GONE);
            tvSpo2Empty.setVisibility(View.VISIBLE);
            return;
        }
        tvSpo2Empty.setVisibility(View.GONE);
        rowSpo2Value.setVisibility(View.VISIBLE);
        tvSpo2Sub.setVisibility(View.VISIBLE);
        tvSpo2.setText(String.valueOf(d.spo2));
        tvSpo2Sub.setText(HealthRepo.whenLabel(d.spo2Day));
    }

    private void renderStress(HealthRepo.Day d) {
        if (!d.hasStress()) {
            rowStressValue.setVisibility(View.GONE);
            tvStressSub.setVisibility(View.GONE);
            tvStressEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvStressEmpty.setVisibility(View.GONE);
        rowStressValue.setVisibility(View.VISIBLE);
        tvStressSub.setVisibility(View.VISIBLE);
        tvStress.setText(String.valueOf(d.stress));
        tvStressSub.setText(HealthRepo.whenLabel(d.stressDay));
    }

    /** 近 7 天趋势：切哪个标签就画哪组数据。 */
    private void renderTrend() {
        if (series == null || !series.hasAny()) {
            chart.setVisibility(View.GONE);
            tvTrendSub.setText(R.string.home_trend_empty);
            return;
        }
        chart.setVisibility(View.VISIBLE);
        float[] v;
        String avg;
        switch (trendKind) {
            case 1:
                v = series.steps;
                avg = String.format(Locale.CHINA, "%,d 步", Math.round(mean(series.steps)));
                break;
            case 2:
                v = series.hr;
                avg = String.format(Locale.CHINA, "%.0f 次/分", mean(series.hr));
                break;
            default:
                v = series.sleep;
                avg = String.format(Locale.CHINA, "%.1f 小时", mean(series.sleep));
                break;
        }
        chart.setData(v, series.labels, avg);
        tvTrendSub.setText(getString(R.string.home_trend_avg, avg));
    }

    /** 只对有数据的那几天取平均，没传上来的天不算。 */
    private float mean(float[] values) {
        float sum = 0;
        int n = 0;
        for (float v : values) {
            if (v > 0) {
                sum += v;
                n++;
            }
        }
        return n == 0 ? 0 : sum / n;
    }

    /** 今日体重：今天记过就显示数值和变化，没记就留一个输入框。 */
    private void renderWeight() {
        if (!isAdded()) return;
        String today = Store.today();
        java.util.List<Map<String, Object>> all = Store.loadWeights(requireContext());
        Map<String, Object> todayWeight = Store.weightOn(requireContext(), today);

        if (todayWeight == null) {
            rowWeightValue.setVisibility(View.GONE);
            rowWeightInput.setVisibility(View.VISIBLE);
            if (all.isEmpty()) {
                tvWeightSub.setText(R.string.weight_not_today);
            } else {
                Map<String, Object> last = all.get(0);
                tvWeightSub.setText(getString(R.string.weight_last,
                        HealthRepo.formatTime(HealthRepo.num(last.get("t"))),
                        String.format(Locale.CHINA, "%.1f", doubleOf(last.get("kg")))));
            }
            return;
        }

        rowWeightValue.setVisibility(View.VISIBLE);
        rowWeightInput.setVisibility(View.GONE);
        double current = doubleOf(todayWeight.get("kg"));
        tvWeight.setText(String.format(Locale.CHINA, "%.1f", current));

        if (all.size() > 1) {
            double previous = doubleOf(all.get(1).get("kg"));
            double delta = current - previous;
            String d = String.format(Locale.CHINA, "%.1f", Math.abs(delta));
            tvWeightSub.setText(delta == 0 ? getString(R.string.weight_delta_same)
                    : delta > 0 ? getString(R.string.weight_delta_up, d)
                    : getString(R.string.weight_delta_down, d));
        } else {
            tvWeightSub.setText("");
        }
    }

    private void saveWeight() {
        tilWeight.setError(null);
        String s = etWeight.getText().toString().trim();
        double kg;
        try {
            kg = Double.parseDouble(s);
        } catch (Exception e) {
            kg = 0;
        }
        if (kg <= 0) {
            tilWeight.setError(getString(R.string.weight_empty_input));
            return;
        }
        Store.addWeight(requireContext(), kg);
        etWeight.setText("");
        hideKeyboard();
        renderWeight();
        Toast.makeText(requireContext(), R.string.weight_saved, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        View focus = requireActivity().getCurrentFocus();
        if (focus == null) return;
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) requireContext()
                        .getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    private double doubleOf(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }

    private void renderBp() {
        if (!isAdded()) return;
        Map<String, Object> latest = Store.latestBp(requireContext());
        if (latest == null) {
            rowBpValue.setVisibility(View.GONE);
            tvBpSub.setText(R.string.home_bp_empty);
            return;
        }
        rowBpValue.setVisibility(View.VISIBLE);
        tvBpValue.setText(getString(R.string.bp_value,
                HealthRepo.num(latest.get("sys")), HealthRepo.num(latest.get("dia"))));
        tvBpSub.setText(getString(R.string.home_bp_sub,
                HealthRepo.formatTime(HealthRepo.num(latest.get("t")))));
    }

    private void renderEmergency() {
        if (!isAdded()) return;
        String phone = Store.emergencyPhone(requireContext());
        if (phone.isEmpty()) {
            btnEmergency.setVisibility(View.GONE);
            return;
        }
        String name = Store.emergencyName(requireContext());
        btnEmergency.setVisibility(View.VISIBLE);
        btnEmergency.setText(getString(R.string.emergency_call, name.isEmpty() ? phone : name));
        btnEmergency.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone)));
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.emergency_call_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showLogin() {
        swipe.setRefreshing(false);
        progress.setVisibility(View.GONE);
        cardError.setVisibility(View.GONE);
        groupData.setVisibility(View.GONE);
        cardLogin.setVisibility(View.VISIBLE);
        loaded = false;
    }

    private void showError(String msg) {
        swipe.setRefreshing(false);
        progress.setVisibility(View.GONE);
        if (loaded) {
            // 已经有数据在屏幕上，就别把它收走
            Toast.makeText(requireContext(), getString(R.string.home_refresh_failed), Toast.LENGTH_SHORT).show();
            return;
        }
        groupData.setVisibility(View.GONE);
        cardLogin.setVisibility(View.GONE);
        cardError.setVisibility(View.VISIBLE);
        tvErrorMsg.setText(msg);
    }

    private void post(Runnable r) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (isAdded()) r.run();
        });
    }

    private String todayLabel() {
        LocalDate d = LocalDate.now();
        String[] week = {"一", "二", "三", "四", "五", "六", "日"};
        return d.getMonthValue() + "月" + d.getDayOfMonth() + "日 星期" + week[d.getDayOfWeek().getValue() - 1];
    }
}
