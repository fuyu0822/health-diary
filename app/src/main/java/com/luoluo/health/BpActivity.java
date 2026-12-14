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

import java.util.List;
import java.util.Map;

/** 血压记录：手环测不了，这里手动记，存在本机。 */
public class BpActivity extends BaseActivity {

    private TextInputLayout tilSys, tilDia;
    private EditText etSys, etDia;
    private LinearLayout list;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bp);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tilSys = findViewById(R.id.til_sys);
        tilDia = findViewById(R.id.til_dia);
        etSys = findViewById(R.id.et_sys);
        etDia = findViewById(R.id.et_dia);
        list = findViewById(R.id.list);
        tvEmpty = findViewById(R.id.tv_empty);

        findViewById(R.id.btn_save).setOnClickListener(v -> save());
        render();
    }

    private void save() {
        tilSys.setError(null);
        tilDia.setError(null);
        String s = etSys.getText().toString().trim();
        String d = etDia.getText().toString().trim();
        boolean ok = true;
        if (s.isEmpty()) {
            tilSys.setError(getString(R.string.bp_sys_empty));
            ok = false;
        }
        if (d.isEmpty()) {
            tilDia.setError(getString(R.string.bp_dia_empty));
            ok = false;
        }
        if (!ok) return;

        Store.addBp(this, Long.parseLong(s), Long.parseLong(d));
        etSys.setText("");
        etDia.setText("");
        hideKeyboard();
        render();
        Toast.makeText(this, R.string.bp_saved, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    private void render() {
        List<Map<String, Object>> items = Store.loadBp(this);
        list.removeAllViews();
        tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            Map<String, Object> item = items.get(i);
            View row = inflater.inflate(R.layout.item_bp, list, false);
            ((TextView) row.findViewById(R.id.tv_value)).setText(
                    getString(R.string.bp_value, HealthRepo.num(item.get("sys")), HealthRepo.num(item.get("dia"))));
            ((TextView) row.findViewById(R.id.tv_time)).setText(
                    HealthRepo.formatTime(HealthRepo.num(item.get("t"))));
            row.findViewById(R.id.btn_delete).setOnClickListener(v -> {
                Store.deleteBp(this, index);
                render();
            });
            list.addView(row);
        }
    }
}
