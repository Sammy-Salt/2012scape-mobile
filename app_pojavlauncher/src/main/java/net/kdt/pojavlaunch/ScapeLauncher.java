package net.kdt.pojavlaunch;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.app.AlertDialog;
import android.util.Log;

import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;
import net.kdt.pojavlaunch.utils.JREUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.services.ProgressServiceKeeper;

public class ScapeLauncher extends BaseActivity {

    private TextView settings;
    private Button playOnline;
    private Button playOffline;
    private static final int FILE_SELECT_CODE_JSON = 0;
    private static final int FILE_SELECT_CODE_ZIP = 1;
    private ProgressServiceKeeper mProgressServiceKeeper;
    private ProgressLayout mProgressLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dummy_launcher);
        settings = findViewById(R.id.settings);
        playOnline = findViewById(R.id.playOnline);
        playOffline = findViewById(R.id.playOffline);
        mProgressLayout = findViewById(R.id.progress_layout);

        ProgressKeeper.addTaskCountListener((mProgressServiceKeeper = new ProgressServiceKeeper(this)));
        ProgressKeeper.addTaskCountListener(mProgressLayout);

        mProgressLayout.observe(ProgressLayout.UNPACK_RUNTIME);
        mProgressLayout.observe(ProgressLayout.INSTALL_MODPACK);

        playOnline.setOnClickListener(view -> {
            if(!runtimeReady()) return;
            Intent intent = new Intent(ScapeLauncher.this, JavaGUILauncherActivity.class);
            startActivity(intent);
        });

        playOffline.setOnClickListener(view -> {
            if(!runtimeReady()) return;
            if(!SinglePlayerSetup.bundled(this)) {
                Toast.makeText(this, "This build does not include the offline game.", Toast.LENGTH_LONG).show();
                return;
            }
            chooseCharacterThenPlay();
        });
        settings.setOnClickListener(view -> showBottomDialog());
        findViewById(R.id.savedLogin).setOnClickListener(view -> showSavedLoginDialog());

        findViewById(R.id.devExport).setOnClickListener(view -> exportLogs());
    }

    private void startOffline() {
        Intent intent = new Intent(ScapeLauncher.this, JavaGUILauncherActivity.class);
        intent.putExtra(JavaGUILauncherActivity.EXTRA_SINGLE_PLAYER, true);
        startActivity(intent);
    }

    /** Play Offline: pick one of the saved characters or make a new one (no password, normal player rights). */
    private void chooseCharacterThenPlay() {
        final java.util.List<String> names = OfflineCharacter.existing();
        if (names.isEmpty()) { newCharacterDialog(); return; }
        final String current = OfflineCharacter.chosen();
        final String[] items = new String[names.size() + 1];
        int checked = -1;
        for (int i = 0; i < names.size(); i++) {
            items[i] = OfflineCharacter.display(names.get(i));
            if (names.get(i).equals(current)) checked = i;
        }
        items[names.size()] = "+ New character...";
        final int[] pick = {checked};
        new AlertDialog.Builder(this)
                .setTitle("Choose your character")
                .setSingleChoiceItems(items, checked, (d, which) -> pick[0] = which)
                .setPositiveButton("Play", (d, w) -> {
                    if (pick[0] < 0) { Toast.makeText(this, "Pick a character first", Toast.LENGTH_SHORT).show(); chooseCharacterThenPlay(); return; }
                    if (pick[0] == names.size()) { newCharacterDialog(); return; }
                    try { OfflineCharacter.choose(names.get(pick[0])); } catch (Exception e) {
                        Toast.makeText(this, "Could not save the choice: " + e, Toast.LENGTH_LONG).show();
                    }
                    startOffline();
                })
                .setNeutralButton("Delete...", (d, w) -> {
                    if (pick[0] < 0 || pick[0] >= names.size()) {
                        Toast.makeText(this, "Pick the character to delete first", Toast.LENGTH_SHORT).show();
                        chooseCharacterThenPlay();
                        return;
                    }
                    confirmDelete(names.get(pick[0]));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDelete(final String username) {
        new AlertDialog.Builder(this)
                .setTitle("Delete character")
                .setMessage("Are you sure you want to delete " + OfflineCharacter.display(username)
                        + "? All of its progress is removed and this cannot be undone.")
                .setPositiveButton("Yes", (d, w) -> {
                    boolean ok = OfflineCharacter.delete(username);
                    Toast.makeText(this, ok ? OfflineCharacter.display(username) + " was deleted" : "Nothing to delete",
                            Toast.LENGTH_SHORT).show();
                    chooseCharacterThenPlay();
                })
                .setNegativeButton("No", (d, w) -> chooseCharacterThenPlay())
                .show();
    }

    private void newCharacterDialog() {
        final android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        final android.widget.EditText name = new android.widget.EditText(this);
        name.setHint("Character name");
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(12)});
        final android.widget.TextView preview = new android.widget.TextView(this);
        preview.setPadding(0, pad / 2, 0, 0);
        box.addView(name);
        box.addView(preview);
        name.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                String u = OfflineCharacter.toUsername(s.toString());
                preview.setText(u == null ? (s.length() == 0 ? "" : "Use 1-12 letters, numbers and spaces.")
                        : "You will be known as: " + OfflineCharacter.display(u));
            }
        });
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("New character")
                .setMessage("A normal player (no admin powers). There is no password.")
                .setView(box)
                .setPositiveButton("Create and play", null)
                .setNegativeButton("Cancel", null)
                .create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String u = OfflineCharacter.toUsername(name.getText().toString());
            if (u == null) { preview.setText("Use 1-12 letters, numbers and spaces."); return; }
            try { OfflineCharacter.choose(u); } catch (Exception e) {
                Toast.makeText(this, "Could not save: " + e, Toast.LENGTH_LONG).show();
                return;
            }
            dlg.dismiss();
            if (!ScapeSettings.skipLogin(this)) Toast.makeText(this, "On the game's login screen just press Log In (what you type there is ignored).", Toast.LENGTH_LONG).show();
            startOffline();
        }));
        dlg.show();
    }

    private void showSavedLoginDialog() {
        final String[] cur = SavedLogin.load();
        final android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        final android.widget.EditText user = new android.widget.EditText(this);
        user.setHint("Username or email");
        user.setSingleLine(true);
        user.setText(cur[0]);
        final android.widget.EditText pass = new android.widget.EditText(this);
        pass.setHint("Password");
        pass.setSingleLine(true);
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setText(cur[1]);
        final android.widget.CheckBox auto = new android.widget.CheckBox(this);
        auto.setText("Press Log In for me");
        auto.setChecked("1".equals(cur[2]));
        box.addView(user);
        box.addView(pass);
        box.addView(auto);
        new AlertDialog.Builder(this)
                .setTitle("Remember login")
                .setMessage("Saved only inside this app on your phone. It is typed into the game's login screen when it appears.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        if (user.getText().length() == 0) SavedLogin.forget();
                        else SavedLogin.save(user.getText().toString(), pass.getText().toString(), auto.isChecked());
                        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Could not save: " + e, Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("Forget", (d, w) -> {
                    SavedLogin.forget();
                    Toast.makeText(this, "Login forgotten", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Saves the game log and a folder listing to the public Download folder, for bug reports. */
    private void exportLogs() {
        new Thread(() -> {
            try {
                String name = "2012scape-log-"
                        + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(new java.util.Date())
                        + ".txt";
                String where = DevLogExporter.saveToDownloads(this, name, DevLogExporter.build());
                runOnUiThread(() -> Toast.makeText(this, "Saved to " + where, Toast.LENGTH_LONG).show());
            } catch (Throwable t) {
                Log.e("DarkanDev", "Log export failed", t);
                runOnUiThread(() -> Toast.makeText(this, "Export failed: " + t, Toast.LENGTH_LONG).show());
            }
        }, "DarkanExport").start();
    }

    private boolean runtimeReady(){
        if(mProgressLayout.hasProcesses()){
            Toast.makeText(this, R.string.tasks_ongoing, Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    private void showBottomDialog() {
        MyDialogFragment dialog = new MyDialogFragment();
        dialog.show(getSupportFragmentManager(), "tag");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ProgressKeeper.removeTaskCountListener(mProgressServiceKeeper);
    }
}