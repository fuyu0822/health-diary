package com.luoluo.health;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import com.luoluo.healthcore.AiClient;

import java.util.List;

/** AI 接口配置：拉取模型、测试模型、保存配置。 */
public class AiConfigActivity extends BaseActivity {

    private TextInputLayout tilEndpoint, tilKey, tilModel;
    private EditText etEndpoint, etKey, etModel;
    private MaterialButton btnFetch, btnTest, btnSave;
    private TextView tvStatus, tvModelsLabel;
    private View cardModels;
    private LinearLayout listModels;

    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_config);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        tilEndpoint = findViewById(R.id.til_endpoint);
        tilKey = findViewById(R.id.til_key);
        tilModel = findViewById(R.id.til_model);
        etEndpoint = findViewById(R.id.et_endpoint);
        etKey = findViewById(R.id.et_key);
        etModel = findViewById(R.id.et_model);
        btnFetch = findViewById(R.id.btn_fetch);
        btnTest = findViewById(R.id.btn_test);
        btnSave = findViewById(R.id.btn_save);
        tvStatus = findViewById(R.id.tv_status);
        tvModelsLabel = findViewById(R.id.tv_models_label);
        cardModels = findViewById(R.id.card_models);
        listModels = findViewById(R.id.list_models);

        // App 里填过就显示填的，否则显示编译时带进来的默认配置
        String[] ai = Store.loadAi(this);
        if (ai != null && !ai[0].isEmpty()) {
            etEndpoint.setText(ai[0]);
            etKey.setText(ai[1]);
            etModel.setText(ai[2]);
        } else {
            etEndpoint.setText(BuildConfig.AI_ENDPOINT);
            etKey.setText(BuildConfig.AI_KEY);
            etModel.setText(BuildConfig.AI_MODEL);
        }

        btnFetch.setOnClickListener(v -> fetchModels());
        btnTest.setOnClickListener(v -> testModel());
        btnSave.setOnClickListener(v -> save());
    }

    // ---------- 三个功能 ----------

    private void fetchModels() {
        if (busy) return;
        if (!checkEndpointAndKey()) return;

        final String endpoint = text(etEndpoint);
        final String key = text(etKey);
        setBusy(true);
        showStatus(getString(R.string.ai_fetching));

        new Thread(() -> {
            try {
                final List<String> list = AiClient.listModels(endpoint, key);
                runOnUiThread(() -> {
                    setBusy(false);
                    renderModels(list);
                });
            } catch (Exception e) {
                final String msg = HealthRepo.shortMsg(e);
                runOnUiThread(() -> {
                    setBusy(false);
                    showStatus(getString(R.string.ai_fetch_none) + "\n" + msg);
                });
            }
        }).start();
    }

    private void testModel() {
        if (busy) return;
        if (!checkAll()) return;

        final String endpoint = text(etEndpoint);
        final String key = text(etKey);
        final String model = text(etModel);
        setBusy(true);
        showStatus(getString(R.string.ai_testing));

        new Thread(() -> {
            long start = System.currentTimeMillis();
            try {
                String reply = AiClient.chatWith(endpoint, key, model,
                        AiClient.msgs(
                                AiClient.sys("你是一个连通性测试助手，只回最短的一句话。"),
                                AiClient.user("请只回复两个字：正常")),
                        32);
                final long cost = System.currentTimeMillis() - start;
                final String answer = reply == null ? "" : reply.trim();
                runOnUiThread(() -> {
                    setBusy(false);
                    showStatus(getString(R.string.ai_test_ok, cost, answer));
                });
            } catch (Exception e) {
                final String msg = HealthRepo.shortMsg(e);
                runOnUiThread(() -> {
                    setBusy(false);
                    showStatus(getString(R.string.ai_test_failed, msg));
                });
            }
        }).start();
    }

    private void save() {
        if (!checkAll()) return;
        Store.saveAi(this, text(etEndpoint), text(etKey), text(etModel));
        Store.applyAi(this);
        Toast.makeText(this, R.string.ai_saved, Toast.LENGTH_SHORT).show();
        finish();
    }

    // ---------- 界面 ----------

    private void renderModels(List<String> list) {
        listModels.removeAllViews();
        if (list == null || list.isEmpty()) {
            tvModelsLabel.setVisibility(View.GONE);
            cardModels.setVisibility(View.GONE);
            showStatus(getString(R.string.ai_fetch_none));
            return;
        }

        showStatus(getString(R.string.ai_fetched, list.size()));
        tvModelsLabel.setVisibility(View.VISIBLE);
        cardModels.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (final String name : list) {
            View row = inflater.inflate(R.layout.item_model, listModels, false);
            ((TextView) row.findViewById(R.id.tv_name)).setText(name);
            row.setTag(name);
            row.setOnClickListener(v -> {
                etModel.setText(name);
                tilModel.setError(null);
                markSelected(name);
            });
            listModels.addView(row);
        }
        markSelected(text(etModel));
    }

    /** 选中的那行打勾，其余不打。 */
    private void markSelected(String model) {
        for (int i = 0; i < listModels.getChildCount(); i++) {
            View row = listModels.getChildAt(i);
            ImageView check = row.findViewById(R.id.iv_check);
            check.setVisibility(model.equals(row.getTag()) ? View.VISIBLE : View.GONE);
        }
    }

    private void showStatus(String s) {
        tvStatus.setVisibility(View.VISIBLE);
        tvStatus.setText(s);
    }

    private void setBusy(boolean b) {
        busy = b;
        btnFetch.setEnabled(!b);
        btnTest.setEnabled(!b);
        btnSave.setEnabled(!b);
    }

    private String text(EditText e) {
        return e.getText().toString().trim();
    }

    // ---------- 校验：错在哪一栏就标在哪一栏 ----------

    private boolean checkEndpointAndKey() {
        tilEndpoint.setError(null);
        tilKey.setError(null);
        boolean ok = true;
        if (text(etEndpoint).isEmpty()) {
            tilEndpoint.setError(getString(R.string.ai_endpoint_empty));
            ok = false;
        }
        if (text(etKey).isEmpty()) {
            tilKey.setError(getString(R.string.ai_key_empty));
            ok = false;
        }
        return ok;
    }

    private boolean checkAll() {
        boolean ok = checkEndpointAndKey();
        tilModel.setError(null);
        if (text(etModel).isEmpty()) {
            tilModel.setError(getString(R.string.ai_model_empty));
            ok = false;
        }
        return ok;
    }
}
