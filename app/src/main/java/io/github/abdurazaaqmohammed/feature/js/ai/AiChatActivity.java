package io.github.abdurazaaqmohammed.feature.js.ai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;

/** Chat with the provider chosen in AI settings. Code lines can be attached to a question. */
public class AiChatActivity extends BaseActivity {
    /** Extra holding text already cut to size by AiChat.slice. */
    public static final String EXTRA_ATTACHMENT = "attachment";

    private static final int MENU_MODEL = 1, MENU_CLEAR = 2, MENU_SETTINGS = 3;
    private static final String[] CLOUDFLARE_MODELS = {
            "@cf/qwen/qwen2.5-coder-32b-instruct",
            "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
            "@cf/mistralai/mistral-small-3.1-24b-instruct",
            "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
            "@cf/google/gemma-3-12b-it",
            "@cf/meta/llama-3.1-8b-instruct-fast"};

    private MaterialToolbar toolbar;
    private LinearLayout messages;
    private ScrollView scroll;
    private TextView badge;
    private EditText input;
    private MaterialButton send;
    private String attachment = "";

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        LinearLayout root = column();
        toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.ai_chat_title);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.getMenu().add(Menu.NONE, MENU_MODEL, 0, R.string.ai_chat_model);
        toolbar.getMenu().add(Menu.NONE, MENU_CLEAR, 1, R.string.ai_chat_clear);
        toolbar.getMenu().add(Menu.NONE, MENU_SETTINGS, 2, R.string.ai_settings_title);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_MODEL) pickModel();
            else if (item.getItemId() == MENU_CLEAR) clear();
            else AiSettingsDialog.show(this, this::render);
            return true;
        });
        root.addView(toolbar);

        messages = column();
        int pad = dp(12);
        messages.setPadding(pad, pad, pad, pad);
        scroll = new ScrollView(this);
        scroll.addView(messages);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        badge = new TextView(this);
        badge.setPadding(pad, dp(6), pad, dp(6));
        badge.setOnClickListener(v -> {
            attachment = "";
            render();
        });
        root.addView(badge);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(pad, dp(4), pad, dp(8));
        input = new EditText(this);
        input.setHint(R.string.ai_chat_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(5);
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        send = new MaterialButton(this);
        send.setText(R.string.ai_chat_send);
        send.setOnClickListener(v -> send());
        bar.addView(send);
        root.addView(bar);
        setContentView(root);

        if (state != null) attachment = state.getString(EXTRA_ATTACHMENT, "");
        else if (getIntent().getStringExtra(EXTRA_ATTACHMENT) != null) {
            attachment = getIntent().getStringExtra(EXTRA_ATTACHMENT);
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(EXTRA_ATTACHMENT, attachment);
    }

    @Override protected void onStart() {
        super.onStart();
        AiChatSession.listener = this::render;
        render();
    }

    @Override protected void onStop() {
        AiChatSession.listener = null;
        super.onStop();
    }

    private void send() {
        if (AiChatSession.waiting) return;
        String question = input.getText().toString().trim();
        if (question.isEmpty() && attachment.isEmpty()) return;
        AiConfig config = new AiSettingsStore(this).activeConfig();
        if (config == null) {
            Toast.makeText(this, R.string.ai_chat_need_key, Toast.LENGTH_LONG).show();
            AiSettingsDialog.show(this, this::render);
            return;
        }
        if (question.isEmpty()) question = getString(R.string.ai_chat_default_question);
        String text = attachment.isEmpty() ? question : question + "\n\n" + attachment;
        input.setText("");
        attachment = "";
        AiChatSession.send(config, text);
        render();
    }

    private void render() {
        messages.removeAllViews();
        for (AiChat.Turn turn : AiChatSession.turns) addBubble(turn);
        if (AiChatSession.turns.isEmpty()) addNote(getString(R.string.ai_chat_empty));
        if (AiChatSession.waiting) addNote(getString(R.string.ai_chat_thinking));
        if (!AiChatSession.error.isEmpty()) addNote(AiChatSession.error);
        if (!AiChatSession.unsent.isEmpty()) {
            if (input.getText().length() == 0) input.setText(AiChatSession.unsent);
            AiChatSession.unsent = "";
        }
        send.setEnabled(!AiChatSession.waiting);
        badge.setVisibility(attachment.isEmpty() ? View.GONE : View.VISIBLE);
        if (!attachment.isEmpty()) {
            badge.setText(getString(R.string.ai_chat_attached, attachment.split("\n", 2)[0]));
        }
        AiConfig config = new AiSettingsStore(this).activeConfig();
        toolbar.setSubtitle(config == null ? "" : config.model.substring(config.model.lastIndexOf('/') + 1));
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void addBubble(AiChat.Turn turn) {
        TextView view = new TextView(this);
        view.setText(turn.text());
        view.setTextSize(14);
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        view.setBackgroundResource(android.R.drawable.dialog_holo_light_frame);
        view.getBackground().setAlpha(turn.fromUser() ? 60 : 25);
        view.setOnLongClickListener(v -> {
            copyMenu(turn.text());
            return true;
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(turn.fromUser() ? dp(32) : 0, 0, 0, dp(8));
        messages.addView(view, params);
    }

    private void addNote(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(12), dp(8), dp(12));
        messages.addView(view);
    }

    private void copyMenu(String text) {
        String code = AiChat.code(text);
        if (code.isEmpty()) {
            copy(text);
            return;
        }
        String[] choices = {getString(R.string.ai_chat_copy_code), getString(R.string.ai_chat_copy_all)};
        new AlertDialog.Builder(this)
                .setItems(choices, (d, w) -> copy(w == 0 ? code : text)).show();
    }

    private void copy(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("AI", text));
        Toast.makeText(this, R.string.ai_chat_copied, Toast.LENGTH_SHORT).show();
    }

    private void clear() {
        AiChatSession.clear();
        attachment = "";
        render();
    }

    private void pickModel() {
        AiSettingsStore store = new AiSettingsStore(this);
        AiConfig config = store.activeConfig();
        if (config == null || config.provider != AiProvider.CLOUDFLARE) {
            AiSettingsDialog.show(this, this::render);
            return;
        }
        new AlertDialog.Builder(this).setTitle(R.string.ai_chat_model)
                .setItems(CLOUDFLARE_MODELS, (d, w) -> {
                    store.save(new AiConfig(config.provider, config.accountId, config.apiKey,
                            CLOUDFLARE_MODELS[w]));
                    render();
                }).show();
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
