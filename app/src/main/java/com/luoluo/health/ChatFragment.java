package com.luoluo.health;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.luoluo.healthcore.AiClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 问问身体：把最近的手环数据塞给 AI，多轮对话。 */
public class ChatFragment extends Fragment {

    private RecyclerView rv;
    private EditText etInput;
    private MaterialButton btnSend;
    private View scrollSuggestions;

    private final List<Msg> messages = new ArrayList<>();
    private final List<Map<String, String>> history = new ArrayList<>();
    private Adapter adapter;
    private boolean busy;

    private static class Msg {
        final String text;
        final boolean me;

        Msg(String text, boolean me) {
            this.text = text;
            this.me = me;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_chat, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);

        rv = v.findViewById(R.id.rv_messages);
        etInput = v.findViewById(R.id.et_input);
        btnSend = v.findViewById(R.id.btn_send);
        scrollSuggestions = v.findViewById(R.id.scroll_suggestions);

        adapter = new Adapter();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        btnSend.setOnClickListener(view -> ask(null));
        v.findViewById(R.id.btn_q1).setOnClickListener(view -> ask(getString(R.string.chat_q1)));
        v.findViewById(R.id.btn_q2).setOnClickListener(view -> ask(getString(R.string.chat_q2)));
        v.findViewById(R.id.btn_q3).setOnClickListener(view -> ask(getString(R.string.chat_q3)));

        etInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                ask(null);
                return true;
            }
            return false;
        });

        if (messages.isEmpty()) {
            add(new Msg(getString(R.string.chat_welcome), false));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        Store.applyAi(requireContext());
    }

    private void ask(String preset) {
        String q = preset != null ? preset : etInput.getText().toString().trim();
        if (q.isEmpty() || busy) return;

        etInput.setText("");
        scrollSuggestions.setVisibility(View.GONE);
        add(new Msg(q, true));

        if (!Store.aiReady()) {
            add(new Msg(getString(R.string.chat_no_ai), false));
            return;
        }
        if (Store.loadSession(requireContext()) == null) {
            add(new Msg(getString(R.string.chat_not_logged_in), false));
            return;
        }

        busy = true;
        btnSend.setEnabled(false);
        final int pending = add(new Msg(getString(R.string.chat_thinking), false));

        new Thread(() -> {
            try {
                Context ctx = requireContext().getApplicationContext();
                String data;
                try {
                    data = HealthRepo.recentText(HealthRepo.api(ctx));
                } catch (Exception e) {
                    data = "手环数据没拉下来：" + HealthRepo.shortMsg(e);
                }

                String sys = "你是陪长辈看身体的助手，说话短、具体、不吓人。\n"
                        + "现在是：" + HealthRepo.nowText() + "。\n"
                        + "对方的基本情况：" + Store.profileText(ctx) + "\n"
                        + "这是最近一段的手环数据：\n" + data + "\n"
                        + "这是对方自己补充记录的：\n" + HealthRepo.extraText(ctx)
                        + "只依据这些数据回答，数据没有就直说没读到，别编。"
                        + "语气像家里人，不像医生，别用专业词。不要用 markdown。";

                List<Map<String, String>> msgs = new ArrayList<>();
                msgs.add(AiClient.sys(sys));
                msgs.addAll(history);
                msgs.add(AiClient.user(q));

                String answer = AiClient.chat(msgs, 700);
                history.add(AiClient.user(q));
                history.add(AiClient.assistant(answer));
                if (history.size() > 8) history.subList(0, history.size() - 8).clear();

                final String text = answer == null ? "" : answer.trim();
                post(() -> {
                    replace(pending, text.isEmpty() ? getString(R.string.chat_empty_answer) : text);
                    done();
                });
            } catch (Exception e) {
                final String msg = HealthRepo.shortMsg(e);
                post(() -> {
                    replace(pending, getString(R.string.chat_failed, msg));
                    done();
                });
            }
        }).start();
    }

    private void done() {
        busy = false;
        btnSend.setEnabled(true);
    }

    private int add(Msg m) {
        messages.add(m);
        adapter.notifyItemInserted(messages.size() - 1);
        rv.scrollToPosition(messages.size() - 1);
        return messages.size() - 1;
    }

    private void replace(int index, String text) {
        if (index < 0 || index >= messages.size()) return;
        messages.set(index, new Msg(text, false));
        adapter.notifyItemChanged(index);
        rv.scrollToPosition(messages.size() - 1);
    }

    private void post(Runnable r) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (isAdded()) r.run();
        });
    }

    private class Adapter extends RecyclerView.Adapter<Holder> {
        @Override
        public int getItemViewType(int position) {
            return messages.get(position).me ? 1 : 0;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int layout = viewType == 1 ? R.layout.item_chat_me : R.layout.item_chat_ai;
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.text.setText(messages.get(position).text);
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }
    }

    private static class Holder extends RecyclerView.ViewHolder {
        final TextView text;

        Holder(@NonNull View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.tv_text);
        }
    }
}
