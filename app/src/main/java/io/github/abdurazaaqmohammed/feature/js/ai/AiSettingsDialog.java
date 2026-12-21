package io.github.abdurazaaqmohammed.feature.js.ai;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.feature.git.GitHubApi;
import io.github.abdurazaaqmohammed.feature.git.GitHubTokenStore;

/** AI Settings: pick a provider, save its keys encrypted, choose the active one, test the connection. */
public final class AiSettingsDialog {
    private AiSettingsDialog() {}

    private static final String[] NAMES = {"Cloudflare Workers AI", "Gemini", "Grok (xAI)"};

    public static void show(@NonNull MainActivity activity, @Nullable Runnable onSaved) {
        Context ctx = BaseDialog.builder(activity).getContext();
        AiSettingsStore store = new AiSettingsStore(activity);
        AiProvider[] providers = AiProvider.values();

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(ctx, 20);
        box.setPadding(pad, pad / 2, pad, 0);

        Spinner spinner = new Spinner(ctx);
        spinner.setAdapter(new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, NAMES));
        EditText account = field(ctx, R.string.ai_account_id, false);
        EditText key = field(ctx, R.string.ai_api_key, true);
        EditText model = field(ctx, R.string.ai_model, false);
        CheckBox use = new CheckBox(ctx);
        use.setText(R.string.ai_use_provider);
        Button test = new Button(ctx);
        test.setText(R.string.ai_test);
        TextView status = new TextView(ctx);
        box.addView(spinner);
        box.addView(account);
        box.addView(key);
        box.addView(model);
        box.addView(use);
        box.addView(test);
        box.addView(status);

        TextView gitTitle = new TextView(ctx);
        gitTitle.setText(R.string.github_pat_title);
        gitTitle.setTextSize(16);
        gitTitle.setPadding(0, UiButtons.dp(ctx, 18), 0, UiButtons.dp(ctx, 4));
        EditText gitToken = field(ctx, R.string.github_pat_hint, true);
        GitHubTokenStore gitTokenStore = new GitHubTokenStore(activity);
        gitToken.setText(gitTokenStore.getToken());
        TextView gitStatus = new TextView(ctx);
        LinearLayout gitActions = new LinearLayout(ctx);
        gitActions.setOrientation(LinearLayout.HORIZONTAL);
        Button gitSave = new Button(ctx);
        gitSave.setText(R.string.ai_save);
        Button gitClear = new Button(ctx);
        gitClear.setText(R.string.github_pat_clear);
        Button gitTest = new Button(ctx);
        gitTest.setText(R.string.ai_test);
        gitActions.addView(gitSave, new LinearLayout.LayoutParams(0, -2, 1));
        gitActions.addView(gitClear, new LinearLayout.LayoutParams(0, -2, 1));
        gitActions.addView(gitTest, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(gitTitle);
        box.addView(gitToken);
        box.addView(gitActions);
        box.addView(gitStatus);

        gitSave.setOnClickListener(v -> gitStatus.setText(
                gitTokenStore.save(gitToken.getText().toString())
                        ? R.string.github_pat_saved : R.string.github_pat_invalid));
        gitClear.setOnClickListener(v -> {
            boolean cleared = gitTokenStore.clear();
            gitToken.setText("");
            gitStatus.setText(cleared ? R.string.github_pat_cleared : R.string.github_pat_clear_failed);
        });
        gitTest.setOnClickListener(v -> {
            String candidate = gitToken.getText().toString().trim();
            if (!GitHubTokenStore.isValidTokenFormat(candidate)) {
                gitStatus.setText(R.string.github_pat_invalid);
                return;
            }
            gitStatus.setText(R.string.github_pat_testing);
            new Thread(() -> {
                String message;
                try {
                    message = activity.getString(R.string.github_pat_connected,
                            new GitHubApi(candidate).testConnection());
                } catch (Exception e) {
                    message = activity.getString(R.string.github_pat_test_failed, String.valueOf(e.getMessage()));
                }
                String result = message;
                activity.runOnUiThread(() -> gitStatus.setText(result));
            }, "github-pat-test").start();
        });

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                AiProvider sel = providers[pos];
                AiConfig c = store.load(sel);
                account.setVisibility(sel == AiProvider.CLOUDFLARE ? View.VISIBLE : View.GONE);
                key.setHint(sel == AiProvider.CLOUDFLARE ? R.string.ai_api_token : R.string.ai_api_key);
                account.setText(c.accountId);
                key.setText(c.apiKey);
                model.setText(c.model);
                model.setHint(sel.defaultModel);
                use.setChecked(store.active() == sel);
                status.setText("");
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        AiProvider current = store.active();
        spinner.setSelection(current == null ? 0 : current.ordinal());

        test.setOnClickListener(v -> {
            AiConfig c = read(providers[spinner.getSelectedItemPosition()], account, key, model);
            if (!c.isComplete()) {
                status.setText(R.string.ai_fill_all);
                return;
            }
            status.setText(R.string.ai_testing);
            new Thread(() -> {
                String msg;
                try {
                    AiClient.ask(c, "Reply with the single word OK.", "ping");
                    msg = activity.getString(R.string.ai_test_ok);
                } catch (RuntimeException e) {
                    msg = activity.getString(R.string.ai_test_fail, String.valueOf(e.getMessage()));
                }
                final String m = msg;
                activity.runOnUiThread(() -> status.setText(m));
            }, "ai-test").start();
        });

        BaseDialog.builder(activity).setTitle(R.string.ai_settings_title).setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.ai_save, (d, w) -> {
                    AiProvider sel = providers[spinner.getSelectedItemPosition()];
                    boolean ok = store.save(read(sel, account, key, model));
                    if (use.isChecked()) store.setActive(sel);
                    else if (store.active() == sel) store.setActive(null);
                    Toast.makeText(activity, ok ? R.string.ai_saved : R.string.ai_save_failed,
                            Toast.LENGTH_SHORT).show();
                    if (ok && onSaved != null) onSaved.run();
                }).show();
    }

    private static AiConfig read(AiProvider p, EditText account, EditText key, EditText model) {
        return new AiConfig(p, account.getText().toString(), key.getText().toString(),
                model.getText().toString());
    }

    private static EditText field(Context ctx, int hint, boolean secret) {
        EditText e = new EditText(ctx);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | (secret
                ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_VARIATION_NORMAL));
        return e;
    }
}
