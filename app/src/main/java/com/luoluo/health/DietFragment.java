package com.luoluo.health;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import com.luoluo.healthcore.AiClient;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 饮食：早餐、午餐、晚餐、加餐各一张卡，只记吃了什么和多少克，卡路里交给 AI 算。 */
public class DietFragment extends Fragment {

    private static final int[] MEAL_NAMES = {
            R.string.diet_meal_breakfast, R.string.diet_meal_lunch,
            R.string.diet_meal_dinner, R.string.diet_meal_snack
    };

    private TextView tvDate, tvTotal, tvTotalSub;
    private LinearLayout container;
    private final List<Meal> meals = new ArrayList<>();
    /** 正在让 AI 算的条目，key 是「餐次|名字|克数」。 */
    private final Set<String> estimating = new HashSet<>();

    private static class Meal {
        int index;
        TextView title, kcal, empty;
        LinearLayout list, form;
        MaterialButton add, cancel, save;
        TextInputLayout tilFood, tilGrams;
        EditText etFood, etGrams;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_diet, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);

        tvDate = v.findViewById(R.id.tv_date);
        tvTotal = v.findViewById(R.id.tv_total);
        tvTotalSub = v.findViewById(R.id.tv_total_sub);
        container = v.findViewById(R.id.container);

        LocalDate d = LocalDate.now();
        String[] week = {"一", "二", "三", "四", "五", "六", "日"};
        tvDate.setText(d.getMonthValue() + "月" + d.getDayOfMonth() + "日 星期"
                + week[d.getDayOfWeek().getValue() - 1]);

        buildMeals();
        render();
    }

    @Override
    public void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) render();
    }

    private void buildMeals() {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        meals.clear();
        container.removeAllViews();

        for (int i = 0; i < MEAL_NAMES.length; i++) {
            final int mealIndex = i;
            View card = inflater.inflate(R.layout.item_meal_card, container, false);

            Meal m = new Meal();
            m.index = i;
            m.title = card.findViewById(R.id.tv_meal);
            m.kcal = card.findViewById(R.id.tv_meal_kcal);
            m.empty = card.findViewById(R.id.tv_empty);
            m.list = card.findViewById(R.id.list);
            m.form = card.findViewById(R.id.form);
            m.add = card.findViewById(R.id.btn_add);
            m.cancel = card.findViewById(R.id.btn_cancel);
            m.save = card.findViewById(R.id.btn_save);
            m.tilFood = card.findViewById(R.id.til_food);
            m.tilGrams = card.findViewById(R.id.til_grams);
            m.etFood = card.findViewById(R.id.et_food);
            m.etGrams = card.findViewById(R.id.et_grams);

            m.title.setText(MEAL_NAMES[i]);
            m.add.setOnClickListener(v -> {
                m.form.setVisibility(View.VISIBLE);
                m.add.setVisibility(View.GONE);
                m.etFood.requestFocus();
            });
            m.cancel.setOnClickListener(v -> closeForm(m));
            m.save.setOnClickListener(v -> addItem(mealIndex, m));

            container.addView(card);
            meals.add(m);
        }
    }

    private void closeForm(Meal m) {
        m.form.setVisibility(View.GONE);
        m.add.setVisibility(View.VISIBLE);
        m.etFood.setText("");
        m.etGrams.setText("");
        m.tilFood.setError(null);
        m.tilGrams.setError(null);
    }

    private void addItem(int mealIndex, Meal m) {
        String name = m.etFood.getText().toString().trim();
        String gramsText = m.etGrams.getText().toString().trim();
        m.tilFood.setError(null);
        m.tilGrams.setError(null);

        boolean ok = true;
        if (name.isEmpty()) {
            m.tilFood.setError(getString(R.string.diet_food_empty));
            ok = false;
        }
        if (gramsText.isEmpty()) {
            m.tilGrams.setError(getString(R.string.diet_grams_empty));
            ok = false;
        }
        if (!ok) return;

        long grams = Long.parseLong(gramsText);
        String day = Store.today();
        List<Map<String, Object>> all = Store.loadDiet(requireContext(), day);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("meal", mealIndex);
        item.put("name", name);
        item.put("grams", grams);
        item.put("kcal", Store.KCAL_UNKNOWN);
        all.add(item);
        Store.saveDiet(requireContext(), day, all);

        closeForm(m);
        render();
        Toast.makeText(requireContext(), R.string.diet_saved, Toast.LENGTH_SHORT).show();
        estimate(mealIndex, name, grams);
    }

    /** 让 AI 估这一条的热量。算不出来就一直是「还没算」，不编数字。 */
    private void estimate(int mealIndex, String name, long grams) {
        if (!Store.aiReady()) return;

        final String key = mealIndex + "|" + name + "|" + grams;
        estimating.add(key);
        render();

        new Thread(() -> {
            long kcal = Store.KCAL_UNKNOWN;
            try {
                String answer = AiClient.chat(AiClient.msgs(
                        AiClient.sys("你是营养师。估算下面这份食物的热量，单位千卡。"
                                + "只回复一个整数，不要单位，不要任何解释。"),
                        AiClient.user(name + " " + grams + "克")), 16);
                kcal = parseKcal(answer);
            } catch (Exception ignored) {
                // 算不出来就留空
            }
            final long result = kcal;
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                estimating.remove(key);
                applyKcal(mealIndex, name, grams, result);
                render();
            });
        }).start();
    }

    private long parseKcal(String answer) {
        if (answer == null) return Store.KCAL_UNKNOWN;
        Matcher m = Pattern.compile("\\d+").matcher(answer);
        if (m.find()) {
            try {
                long v = Long.parseLong(m.group());
                return v > 0 ? v : Store.KCAL_UNKNOWN;
            } catch (Exception ignored) {
                return Store.KCAL_UNKNOWN;
            }
        }
        return Store.KCAL_UNKNOWN;
    }

    private void applyKcal(int mealIndex, String name, long grams, long kcal) {
        String day = Store.today();
        List<Map<String, Object>> all = Store.loadDiet(requireContext(), day);
        for (Map<String, Object> it : all) {
            boolean same = HealthRepo.num(it.get("meal")) == mealIndex
                    && name.equals(it.get("name"))
                    && HealthRepo.num(it.get("grams")) == grams
                    && HealthRepo.num(it.get("kcal")) <= 0;
            if (same) {
                it.put("kcal", kcal);
                break;
            }
        }
        Store.saveDiet(requireContext(), day, all);
    }

    private void render() {
        if (!isAdded() || meals.isEmpty()) return;
        String day = Store.today();
        List<Map<String, Object>> all = Store.loadDiet(requireContext(), day);
        LayoutInflater inflater = LayoutInflater.from(requireContext());

        long total = 0;
        int pending = 0;

        for (Meal m : meals) {
            m.list.removeAllViews();
            long mealTotal = 0;
            int mealCount = 0;
            int mealPending = 0;

            for (int i = 0; i < all.size(); i++) {
                Map<String, Object> it = all.get(i);
                if (HealthRepo.num(it.get("meal")) != m.index) continue;
                mealCount++;

                final int globalIndex = i;
                long kcal = HealthRepo.num(it.get("kcal"));
                String name = String.valueOf(it.get("name"));
                long grams = HealthRepo.num(it.get("grams"));
                boolean busy = estimating.contains(m.index + "|" + name + "|" + grams);

                if (kcal > 0) {
                    mealTotal += kcal;
                    total += kcal;
                } else if (!busy) {
                    pending++;
                    mealPending++;
                }

                View row = inflater.inflate(R.layout.item_diet, m.list, false);
                ((TextView) row.findViewById(R.id.tv_food)).setText(
                        getString(R.string.diet_item, name, grams));
                ((TextView) row.findViewById(R.id.tv_kcal)).setText(
                        kcal > 0 ? getString(R.string.diet_kcal, kcal)
                                : busy ? getString(R.string.diet_estimating)
                                : getString(R.string.diet_kcal_unknown));
                row.findViewById(R.id.btn_delete).setOnClickListener(v -> {
                    List<Map<String, Object>> now = Store.loadDiet(requireContext(), day);
                    if (globalIndex < now.size()) {
                        now.remove(globalIndex);
                        Store.saveDiet(requireContext(), day, now);
                        render();
                    }
                });
                m.list.addView(row);
            }

            m.empty.setVisibility(mealCount == 0 ? View.VISIBLE : View.GONE);
            m.kcal.setText(mealCount == 0 ? ""
                    : mealPending > 0 && mealTotal == 0 ? getString(R.string.diet_kcal_unknown)
                    : getString(R.string.diet_kcal, mealTotal));
        }

        if (all.isEmpty()) {
            tvTotal.setText(R.string.diet_total_empty);
            tvTotalSub.setText("");
            return;
        }
        // 一条都没算出来时别写「0 千卡」，那会让人以为今天没吃
        tvTotal.setText(total > 0 ? getString(R.string.diet_total, total)
                : getString(R.string.diet_total_none));
        StringBuilder sub = new StringBuilder();
        if (pending > 0) sub.append(getString(R.string.diet_total_pending, pending));
        if (!Store.aiReady()) {
            if (sub.length() > 0) sub.append("\n");
            sub.append(getString(R.string.diet_no_ai));
        }
        tvTotalSub.setText(sub.toString());
    }
}
