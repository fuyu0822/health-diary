package com.luoluo.health;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 体重历史：近 30 天折线 + 每一条记录。 */
public class WeightActivity extends BaseActivity {

    private TextInputLayout tilWeight;
    private EditText etWeight;
    private View cardChart;
    private LineChartView chart;
    private TextView tvEmpty;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_weight);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tilWeight = findViewById(R.id.til_weight);
        etWeight = findViewById(R.id.et_weight);
        cardChart = findViewById(R.id.card_chart);
        chart = findViewById(R.id.chart);
        tvEmpty = findViewById(R.id.tv_empty);
        list = findViewById(R.id.list);

        findViewById(R.id.btn_save).setOnClickListener(v -> save());
        render();
    }

    private void save() {
        tilWeight.setError(null);
        String s = etWeight.getText().toString().trim();
        if (s.isEmpty()) {
            tilWeight.setError(getString(R.string.weight_empty_input));
            return;
        }
        double kg;
        try {
            kg = Double.parseDouble(s);
        } catch (Exception e) {
            tilWeight.setError(getString(R.string.weight_empty_input));
            return;
        }
        if (kg <= 0) {
            tilWeight.setError(getString(R.string.weight_empty_input));
            return;
        }

        Store.addWeight(this, kg);
        etWeight.setText("");
        render();
        Toast.makeText(this, R.string.weight_saved, Toast.LENGTH_SHORT).show();
    }

    private void render() {
        List<Map<String, Object>> items = Store.loadWeights(this); // 新的在前
        list.removeAllViews();
        tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);

        // 折线图：最近 30 条，按时间从早到晚
        if (items.isEmpty()) {
            cardChart.setVisibility(View.GONE);
        } else {
            cardChart.setVisibility(View.VISIBLE);
            List<Map<String, Object>> recent = new ArrayList<>(items.subList(0, Math.min(30, items.size())));
            Collections.reverse(recent);
            float[] values = new float[recent.size()];
            String[] labels = new String[recent.size()];
            for (int i = 0; i < recent.size(); i++) {
                Map<String, Object> m = recent.get(i);
                values[i] = (float) doubleOf(m.get("kg"));
                String day = Store.dayOf(HealthRepo.num(m.get("t")));
                labels[i] = day.length() >= 10 ? day.substring(5) : day;
            }
            chart.setData(values, labels);
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            Map<String, Object> m = items.get(i);
            View row = inflater.inflate(R.layout.item_weight, list, false);
            ((TextView) row.findViewById(R.id.tv_value)).setText(
                    String.format(Locale.CHINA, "%.1f %s", doubleOf(m.get("kg")), getString(R.string.weight_unit)));
            ((TextView) row.findViewById(R.id.tv_time)).setText(
                    HealthRepo.formatTime(HealthRepo.num(m.get("t"))));
            row.findViewById(R.id.btn_delete).setOnClickListener(v -> {
                Store.deleteWeight(this, index);
                render();
            });
            list.addView(row);
        }
    }

    private double doubleOf(Object o) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }
}
