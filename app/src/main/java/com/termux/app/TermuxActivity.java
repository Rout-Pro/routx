package com.termux.app;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.net.Uri;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.IBinder;
import android.view.ContextMenu;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.R;
import com.termux.app.api.file.FileReceiverActivity;
import com.termux.app.terminal.TermuxActivityRootView;
import com.termux.app.terminal.TermuxTerminalSessionActivityClient;
import com.termux.app.terminal.io.TermuxTerminalExtraKeys;
import com.termux.shared.activities.ReportActivity;
import com.termux.shared.activity.ActivityUtils;
import com.termux.shared.activity.media.AppCompatActivityUtils;
import com.termux.shared.data.IntentUtils;
import com.termux.shared.android.PermissionUtils;
import com.termux.shared.data.DataUtils;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_ACTIVITY;
import com.termux.app.activities.HelpActivity;
import com.termux.app.activities.SettingsActivity;
import com.termux.shared.termux.crash.TermuxCrashUtils;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.app.terminal.TermuxSessionsListViewController;
import com.termux.app.terminal.io.TerminalToolbarViewPager;
import com.termux.app.terminal.TermuxTerminalViewClient;
import com.termux.shared.termux.extrakeys.ExtraKeysView;
import com.termux.shared.termux.interact.TextInputDialogUtils;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxUtils;
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession;
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties;
import com.termux.shared.termux.theme.TermuxThemeUtils;
import com.termux.shared.theme.NightMode;
import com.termux.shared.view.ViewUtils;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.viewpager.widget.ViewPager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * A terminal emulator activity.
 * <p/>
 * See
 * <ul>
 * <li>http://www.mongrel-phones.com.au/default/how_to_make_a_local_service_and_bind_to_it_in_android</li>
 * <li>https://code.google.com/p/android/issues/detail?id=6426</li>
 * </ul>
 * about memory leaks.
 */
public final class TermuxActivity extends AppCompatActivity implements ServiceConnection {

    /**
     * The connection to the {@link TermuxService}. Requested in {@link #onCreate(Bundle)} with a call to
     * {@link #bindService(Intent, ServiceConnection, int)}, and obtained and stored in
     * {@link #onServiceConnected(ComponentName, IBinder)}.
     */
    TermuxService mTermuxService;

    /**
     * The {@link TerminalView} shown in  {@link TermuxActivity} that displays the terminal.
     */
    TerminalView mTerminalView;

    /**
     *  The {@link TerminalViewClient} interface implementation to allow for communication between
     *  {@link TerminalView} and {@link TermuxActivity}.
     */
    TermuxTerminalViewClient mTermuxTerminalViewClient;

    /**
     *  The {@link TerminalSessionClient} interface implementation to allow for communication between
     *  {@link TerminalSession} and {@link TermuxActivity}.
     */
    TermuxTerminalSessionActivityClient mTermuxTerminalSessionActivityClient;

    /**
     * Termux app shared preferences manager.
     */
    private TermuxAppSharedPreferences mPreferences;

    /**
     * Termux app SharedProperties loaded from termux.properties
     */
    private TermuxAppSharedProperties mProperties;

    /**
     * The root view of the {@link TermuxActivity}.
     */
    TermuxActivityRootView mTermuxActivityRootView;

    /**
     * The space at the bottom of {@link @mTermuxActivityRootView} of the {@link TermuxActivity}.
     */
    View mTermuxActivityBottomSpaceView;

    /**
     * The terminal extra keys view.
     */
    ExtraKeysView mExtraKeysView;

    /**
     * The client for the {@link #mExtraKeysView}.
     */
    TermuxTerminalExtraKeys mTermuxTerminalExtraKeys;

    /**
     * The termux sessions list controller.
     */
    TermuxSessionsListViewController mTermuxSessionListViewController;

    /**
     * The {@link TermuxActivity} broadcast receiver for various things like terminal style configuration changes.
     */
    private final BroadcastReceiver mTermuxActivityBroadcastReceiver = new TermuxActivityBroadcastReceiver();

    /**
     * The last toast shown, used cancel current toast before showing new in {@link #showToast(String, boolean)}.
     */
    Toast mLastToast;

    /**
     * If between onResume() and onStop(). Note that only one session is in the foreground of the terminal view at the
     * time, so if the session causing a change is not in the foreground it should probably be treated as background.
     */
    private boolean mIsVisible;

    /**
     * If onResume() was called after onCreate().
     */
    private boolean mIsOnResumeAfterOnCreate = false;

    /**
     * If activity was restarted like due to call to {@link #recreate()} after receiving
     * {@link TERMUX_ACTIVITY#ACTION_RELOAD_STYLE}, system dark night mode was changed or activity
     * was killed by android.
     */
    private boolean mIsActivityRecreated = false;

    /**
     * The {@link TermuxActivity} is in an invalid state and must not be run.
     */
    private boolean mIsInvalidState;

    private int mNavBarHeight;

    private float mTerminalToolbarDefaultHeight;


    private static final int CONTEXT_MENU_SELECT_URL_ID = 0;
    private static final int CONTEXT_MENU_SHARE_TRANSCRIPT_ID = 1;
    private static final int CONTEXT_MENU_SHARE_SELECTED_TEXT = 10;
    private static final int CONTEXT_MENU_AUTOFILL_USERNAME = 11;
    private static final int CONTEXT_MENU_AUTOFILL_PASSWORD = 2;
    private static final int CONTEXT_MENU_RESET_TERMINAL_ID = 3;
    private static final int CONTEXT_MENU_KILL_PROCESS_ID = 4;
    private static final int CONTEXT_MENU_STYLING_ID = 5;
    private static final int CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON = 6;
    private static final int CONTEXT_MENU_HELP_ID = 7;
    private static final int CONTEXT_MENU_SETTINGS_ID = 8;
    private static final int CONTEXT_MENU_REPORT_ID = 9;

    private static final String ARG_TERMINAL_TOOLBAR_TEXT_INPUT = "terminal_toolbar_text_input";
    private static final String ARG_ACTIVITY_RECREATED = "activity_recreated";

    private static final String LOG_TAG = "TermuxActivity";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        Logger.logDebug(LOG_TAG, "onCreate");
        mIsOnResumeAfterOnCreate = true;

        if (savedInstanceState != null)
            mIsActivityRecreated = savedInstanceState.getBoolean(ARG_ACTIVITY_RECREATED, false);

        // Delete ReportInfo serialized object files from cache older than 14 days
        ReportActivity.deleteReportInfoFilesOlderThanXDays(this, 14, false);

        // Load Termux app SharedProperties from disk
        mProperties = TermuxAppSharedProperties.getProperties();
        reloadProperties();

        setActivityTheme();

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_termux);

        // Load termux shared preferences
        // This will also fail if TermuxConstants.TERMUX_PACKAGE_NAME does not equal applicationId
        mPreferences = TermuxAppSharedPreferences.build(this, true);
        if (mPreferences == null) {
            // An AlertDialog should have shown to kill the app, so we don't continue running activity code
            mIsInvalidState = true;
            return;
        }

        setMargins();

        mTermuxActivityRootView = findViewById(R.id.activity_termux_root_view);
        mTermuxActivityRootView.setActivity(this);
        mTermuxActivityBottomSpaceView = findViewById(R.id.activity_termux_bottom_space_view);
        mTermuxActivityRootView.setOnApplyWindowInsetsListener(new TermuxActivityRootView.WindowInsetsListener());

        View content = findViewById(android.R.id.content);
        content.setOnApplyWindowInsetsListener((v, insets) -> {
            mNavBarHeight = insets.getSystemWindowInsetBottom();
            return insets;
        });

        if (mProperties.isUsingFullScreen()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }

        setTermuxTerminalViewAndClients();

        setTerminalToolbarView(savedInstanceState);

        setSettingsButtonView();

        setNewSessionButtonView();

        setToggleKeyboardView();

        setRoutxDockView();

        registerForContextMenu(mTerminalView);

        FileReceiverActivity.updateFileReceiverActivityComponentsState(this);

        try {
            // Start the {@link TermuxService} and make it run regardless of who is bound to it
            Intent serviceIntent = new Intent(this, TermuxService.class);
            startService(serviceIntent);

            // Attempt to bind to the service, this will call the {@link #onServiceConnected(ComponentName, IBinder)}
            // callback if it succeeds.
            if (!bindService(serviceIntent, this, 0))
                throw new RuntimeException("bindService() failed");
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG,"RoutX failed to start its service", e);
            Logger.showToast(this,
                getString(e.getMessage() != null && e.getMessage().contains("app is in background") ?
                    R.string.error_termux_service_start_failed_bg : R.string.error_termux_service_start_failed_general),
                true);
            mIsInvalidState = true;
            return;
        }

        // Send the {@link TermuxConstants#BROADCAST_TERMUX_OPENED} broadcast to notify apps that Termux
        // app has been opened.
        TermuxUtils.sendTermuxOpenedBroadcast(this);
    }

    @Override
    public void onStart() {
        super.onStart();

        Logger.logDebug(LOG_TAG, "onStart");

        if (mIsInvalidState) return;

        mIsVisible = true;

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onStart();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onStart();

        if (mPreferences.isTerminalMarginAdjustmentEnabled())
            addTermuxActivityRootViewGlobalLayoutListener();

        registerTermuxActivityBroadcastReceiver();
    }

    @Override
    public void onResume() {
        super.onResume();

        Logger.logVerbose(LOG_TAG, "onResume");

        if (mIsInvalidState) return;

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onResume();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onResume();

        // Check if a crash happened on last run of the app or if a plugin crashed and show a
        // notification with the crash details if it did
        TermuxCrashUtils.notifyAppCrashFromCrashLogFile(this, LOG_TAG);

        mIsOnResumeAfterOnCreate = false;
    }

    @Override
    protected void onStop() {
        super.onStop();

        Logger.logDebug(LOG_TAG, "onStop");

        if (mIsInvalidState) return;

        mIsVisible = false;

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onStop();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onStop();

        removeTermuxActivityRootViewGlobalLayoutListener();

        unregisterTermuxActivityBroadcastReceiver();
        getDrawer().closeDrawers();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Logger.logDebug(LOG_TAG, "onDestroy");

        if (mIsInvalidState) return;

        if (mTermuxService != null) {
            // Do not leave service and session clients with references to activity.
            mTermuxService.unsetTermuxTerminalSessionClient();
            mTermuxService = null;
        }

        try {
            unbindService(this);
        } catch (Exception e) {
            // ignore.
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle savedInstanceState) {
        Logger.logVerbose(LOG_TAG, "onSaveInstanceState");

        super.onSaveInstanceState(savedInstanceState);
        saveTerminalToolbarTextInput(savedInstanceState);
        savedInstanceState.putBoolean(ARG_ACTIVITY_RECREATED, true);
    }





    /**
     * Part of the {@link ServiceConnection} interface. The service is bound with
     * {@link #bindService(Intent, ServiceConnection, int)} in {@link #onCreate(Bundle)} which will cause a call to this
     * callback method.
     */
    @Override
    public void onServiceConnected(ComponentName componentName, IBinder service) {
        Logger.logDebug(LOG_TAG, "onServiceConnected");

        mTermuxService = ((TermuxService.LocalBinder) service).service;

        setTermuxSessionsListView();

        final Intent intent = getIntent();
        setIntent(null);

        if (mTermuxService.isTermuxSessionsEmpty()) {
            if (mIsVisible) {
                TermuxInstaller.setupBootstrapIfNeeded(TermuxActivity.this, () -> {
                    if (mTermuxService == null) return; // Activity might have been destroyed.
                    try {
                        boolean launchFailsafe = false;
                        if (intent != null && intent.getExtras() != null) {
                            launchFailsafe = intent.getExtras().getBoolean(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false);
                        }
                        mTermuxTerminalSessionActivityClient.addNewSession(launchFailsafe, null);
                    } catch (WindowManager.BadTokenException e) {
                        // Activity finished - ignore.
                    }
                });
            } else {
                // The service connected while not in foreground - just bail out.
                finishActivityIfNotFinishing();
            }
        } else {
            // If termux was started from launcher "New session" shortcut and activity is recreated,
            // then the original intent will be re-delivered, resulting in a new session being re-added
            // each time.
            if (!mIsActivityRecreated && intent != null && Intent.ACTION_RUN.equals(intent.getAction())) {
                // Android 7.1 app shortcut from res/xml/shortcuts.xml.
                boolean isFailSafe = intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false);
                mTermuxTerminalSessionActivityClient.addNewSession(isFailSafe, null);
            } else {
                mTermuxTerminalSessionActivityClient.setCurrentSession(mTermuxTerminalSessionActivityClient.getCurrentStoredSessionOrLast());
            }
        }

        // Update the {@link TerminalSession} and {@link TerminalEmulator} clients.
        mTermuxService.setTermuxTerminalSessionClient(mTermuxTerminalSessionActivityClient);
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        Logger.logDebug(LOG_TAG, "onServiceDisconnected");

        // Respect being stopped from the {@link TermuxService} notification action.
        finishActivityIfNotFinishing();
    }






    private void reloadProperties() {
        mProperties.loadTermuxPropertiesFromDisk();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onReloadProperties();
    }



    private void setActivityTheme() {
        // Update NightMode.APP_NIGHT_MODE
        TermuxThemeUtils.setAppNightMode(mProperties.getNightMode());

        // Set activity night mode. If NightMode.SYSTEM is set, then android will automatically
        // trigger recreation of activity when uiMode/dark mode configuration is changed so that
        // day or night theme takes affect.
        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true);
    }

    private void setMargins() {
        RelativeLayout relativeLayout = findViewById(R.id.activity_termux_root_relative_layout);
        int marginHorizontal = mProperties.getTerminalMarginHorizontal();
        int marginVertical = mProperties.getTerminalMarginVertical();
        ViewUtils.setLayoutMarginsInDp(relativeLayout, marginHorizontal, marginVertical, marginHorizontal, marginVertical);
    }



    public void addTermuxActivityRootViewGlobalLayoutListener() {
        getTermuxActivityRootView().getViewTreeObserver().addOnGlobalLayoutListener(getTermuxActivityRootView());
    }

    public void removeTermuxActivityRootViewGlobalLayoutListener() {
        if (getTermuxActivityRootView() != null)
            getTermuxActivityRootView().getViewTreeObserver().removeOnGlobalLayoutListener(getTermuxActivityRootView());
    }



    private void setTermuxTerminalViewAndClients() {
        // Set termux terminal view and session clients
        mTermuxTerminalSessionActivityClient = new TermuxTerminalSessionActivityClient(this);
        mTermuxTerminalViewClient = new TermuxTerminalViewClient(this, mTermuxTerminalSessionActivityClient);

        // Set termux terminal view
        mTerminalView = findViewById(R.id.terminal_view);
        mTerminalView.setTerminalViewClient(mTermuxTerminalViewClient);

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onCreate();

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onCreate();
    }

    private void setTermuxSessionsListView() {
        ListView termuxSessionsListView = findViewById(R.id.terminal_sessions_list);
        mTermuxSessionListViewController = new TermuxSessionsListViewController(this, mTermuxService.getTermuxSessions());
        termuxSessionsListView.setAdapter(mTermuxSessionListViewController);
        termuxSessionsListView.setOnItemClickListener(mTermuxSessionListViewController);
        termuxSessionsListView.setOnItemLongClickListener(mTermuxSessionListViewController);
    }



    private void setTerminalToolbarView(Bundle savedInstanceState) {
        mTermuxTerminalExtraKeys = new TermuxTerminalExtraKeys(this, mTerminalView,
            mTermuxTerminalViewClient, mTermuxTerminalSessionActivityClient);

        final ViewPager terminalToolbarViewPager = getTerminalToolbarViewPager();
        if (mPreferences.shouldShowTerminalToolbar()) terminalToolbarViewPager.setVisibility(View.VISIBLE);

        ViewGroup.LayoutParams layoutParams = terminalToolbarViewPager.getLayoutParams();
        mTerminalToolbarDefaultHeight = layoutParams.height;

        setTerminalToolbarHeight();

        String savedTextInput = null;
        if (savedInstanceState != null)
            savedTextInput = savedInstanceState.getString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT);

        terminalToolbarViewPager.setAdapter(new TerminalToolbarViewPager.PageAdapter(this, savedTextInput));
        terminalToolbarViewPager.addOnPageChangeListener(new TerminalToolbarViewPager.OnPageChangeListener(this, terminalToolbarViewPager));
    }

    private void setTerminalToolbarHeight() {
        final ViewPager terminalToolbarViewPager = getTerminalToolbarViewPager();
        if (terminalToolbarViewPager == null) return;

        ViewGroup.LayoutParams layoutParams = terminalToolbarViewPager.getLayoutParams();
        layoutParams.height = Math.round(mTerminalToolbarDefaultHeight *
            (mTermuxTerminalExtraKeys.getExtraKeysInfo() == null ? 0 : mTermuxTerminalExtraKeys.getExtraKeysInfo().getMatrix().length) *
            mProperties.getTerminalToolbarHeightScaleFactor());
        terminalToolbarViewPager.setLayoutParams(layoutParams);
    }

    public void toggleTerminalToolbar() {
        final ViewPager terminalToolbarViewPager = getTerminalToolbarViewPager();
        if (terminalToolbarViewPager == null) return;

        final boolean showNow = mPreferences.toogleShowTerminalToolbar();
        Logger.showToast(this, (showNow ? getString(R.string.msg_enabling_terminal_toolbar) : getString(R.string.msg_disabling_terminal_toolbar)), true);
        terminalToolbarViewPager.setVisibility(showNow ? View.VISIBLE : View.GONE);
        if (showNow && isTerminalToolbarTextInputViewSelected()) {
            // Focus the text input view if just revealed.
            findViewById(R.id.terminal_toolbar_text_input).requestFocus();
        }
    }

    private void saveTerminalToolbarTextInput(Bundle savedInstanceState) {
        if (savedInstanceState == null) return;

        final EditText textInputView = findViewById(R.id.terminal_toolbar_text_input);
        if (textInputView != null) {
            String textInput = textInputView.getText().toString();
            if (!textInput.isEmpty()) savedInstanceState.putString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT, textInput);
        }
    }



    private void setSettingsButtonView() {
        ImageButton settingsButton = findViewById(R.id.settings_button);
        settingsButton.setOnClickListener(v -> {
            ActivityUtils.startActivity(this, new Intent(this, SettingsActivity.class));
        });
    }

    private void setNewSessionButtonView() {
        View newSessionButton = findViewById(R.id.new_session_button);
        newSessionButton.setOnClickListener(v -> mTermuxTerminalSessionActivityClient.addNewSession(false, null));
        newSessionButton.setOnLongClickListener(v -> {
            TextInputDialogUtils.textInput(TermuxActivity.this, R.string.title_create_named_session, null,
                R.string.action_create_named_session_confirm, text -> mTermuxTerminalSessionActivityClient.addNewSession(false, text),
                R.string.action_new_session_failsafe, text -> mTermuxTerminalSessionActivityClient.addNewSession(true, text),
                -1, null, null);
            return true;
        });
    }

    private void setToggleKeyboardView() {
        findViewById(R.id.toggle_keyboard_button).setOnClickListener(v -> {
            mTermuxTerminalViewClient.onToggleSoftKeyboardRequest();
            getDrawer().closeDrawers();
        });

        findViewById(R.id.toggle_keyboard_button).setOnLongClickListener(v -> {
            toggleTerminalToolbar();
            return true;
        });
    }






    // ---------------------------------------------------------------------
    // RoutX bottom dock: Terminal / Linux (Kali NetHunter Rootless) /
    // KaliGPT (upstream installer, not bundled) / OSINT (Sherlock) / Settings.
    // ---------------------------------------------------------------------

    private static final String ROUTX_SESSION_TERMINAL = "Terminal";
    private static final String ROUTX_SESSION_KALI = "Kali Linux";
    private static final String ROUTX_SESSION_KALIGPT = "KaliGPT";
    private static final String ROUTX_SESSION_OSINT = "OSINT";
    private static final int ROUTX_RED = Color.parseColor("#FF2A2A");

    private void setRoutxDockView() {
        EditText toolsSearch = findViewById(R.id.routx_tools_search);
        if (toolsSearch != null) toolsSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            public void onTextChanged(CharSequence c, int a, int b, int d) { routxRefreshToolsSidebar(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        View toolsButton = findViewById(R.id.routx_tools_button);
        if (toolsButton != null) toolsButton.setOnClickListener(v -> {
            routxRefreshToolsSidebar();
            getDrawer().openDrawer(Gravity.END);
        });
        routxRefreshSuggestions();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            private String lastContext = "";
            public void run() {
                TerminalSession cur = getCurrentSession();
                String ctx = cur == null || cur.mSessionName == null ? "" : cur.mSessionName;
                if (!ctx.equals(lastContext)) { lastContext = ctx; routxRefreshSuggestions(); }
                new Handler(Looper.getMainLooper()).postDelayed(this, 1500);
            }
        }, 1500);
        findViewById(R.id.dock_terminal).setOnClickListener(v -> {
            routxDockSelect(R.id.dock_terminal_label);
            routxOpenSession(ROUTX_SESSION_TERMINAL, null);
        });
        findViewById(R.id.dock_linux).setOnClickListener(v -> {
            routxDockSelect(R.id.dock_linux_label);
            routxOpenLinux();
        });
        findViewById(R.id.dock_kaligpt).setOnClickListener(v -> {
            routxDockSelect(R.id.dock_kaligpt_label);
            routxOpenKaliGpt();
        });
        findViewById(R.id.dock_osint).setOnClickListener(v -> {
            routxDockSelect(R.id.dock_osint_label);
            routxOpenOsint();
        });
        findViewById(R.id.dock_settings).setOnClickListener(v -> {
            routxDockSelect(R.id.dock_settings_label);
            ActivityUtils.startActivity(this, new Intent(this, SettingsActivity.class));
        });
    }


    // Command suggestion chips above the dock: context (Terminal/Kali/
    // KaliGPT/tool session) + recent shell history. Tap inserts the command
    // into the terminal; complete commands run immediately, commands that
    // need an argument are inserted with a trailing space ready to type.
    private void routxRefreshSuggestions() {
        LinearLayout row = findViewById(R.id.routx_suggest_row);
        if (row == null) return;
        row.removeAllViews();
        TerminalSession cur = getCurrentSession();
        String ctx = cur == null || cur.mSessionName == null ? "Terminal" : cur.mSessionName;
        java.util.LinkedHashMap<String, Boolean> cmds = new java.util.LinkedHashMap<>();
        if (ROUTX_SESSION_KALI.equals(ctx)) {
            cmds.put("whoami", true); cmds.put("id", true); cmds.put("pwd", true);
            cmds.put("ls -la", true); cmds.put("ip a", true);
            cmds.put("apt update", true); cmds.put("apt install ", false);
            cmds.put("cd ", false); cmds.put("clear", true); cmds.put("exit", true);
        } else if (ROUTX_SESSION_KALIGPT.equals(ctx)) {
            cmds.put("kaligpt", true); cmds.put("kaligpt --help", true);
            cmds.put("kaligpt --setup-keys", true); cmds.put("clear", true);
        } else if (ROUTX_SESSION_OSINT.equals(ctx) || "PhoneScope".equals(ctx)
                || "PhoneInfoga".equals(ctx)) {
            cmds.put("q", true);
        } else if (!ROUTX_SESSION_TERMINAL.equals(ctx)) {
            // A tool session: quit prompt, clear, help-style next steps.
            cmds.put("q", true); cmds.put("--help", true); cmds.put("clear", true);
        } else {
            cmds.put("ls", true); cmds.put("pwd", true); cmds.put("cd ", false);
            cmds.put("cd ..", true); cmds.put("clear", true);
            cmds.put("pkg update", true); cmds.put("pkg install ", false);
            cmds.put("pkg search ", false); cmds.put("python3 ", false);
            cmds.put("nh", true); cmds.put("history", true);
        }
        // Recent history (unique, newest first, max 5) as insert-only chips.
        try {
            File hist = new File(TermuxConstants.TERMUX_HOME_DIR, ".bash_history");
            if (hist.isFile()) {
                List<String> lines = java.nio.file.Files.readAllLines(hist.toPath());
                java.util.HashSet<String> seen = new java.util.HashSet<>(cmds.keySet());
                int added = 0;
                for (int i = lines.size() - 1; i >= 0 && added < 5; i--) {
                    String line = lines.get(i).trim();
                    if (line.isEmpty() || line.length() > 60 || !seen.add(line)) continue;
                    cmds.put(line, false); added++;
                }
            }
        } catch (Exception ignored) {}
        for (java.util.Map.Entry<String, Boolean> e : cmds.entrySet()) {
            TextView chip = new TextView(this);
            chip.setText(e.getKey().trim());
            chip.setTextColor(Color.WHITE); chip.setTextSize(13);
            chip.setSingleLine(true);
            chip.setPadding(routxDp(14), routxDp(7), routxDp(14), routxDp(7));
            android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
            bg.setColor(Color.parseColor("#FF161616"));
            bg.setCornerRadius(routxDp(18));
            bg.setStroke(routxDp(1), Color.parseColor("#FF3A0A0A"));
            chip.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(routxDp(8));
            chip.setLayoutParams(lp);
            String command = e.getKey(); boolean run = e.getValue();
            chip.setOnClickListener(v -> {
                TerminalSession session = getCurrentSession();
                if (session == null || session.getPid() <= 0) return;
                String text = run ? command + "\n" : command;
                byte[] data = text.getBytes(StandardCharsets.UTF_8);
                session.write(data, 0, data.length);
                if (mTerminalView != null) mTerminalView.requestFocus();
                new Handler(Looper.getMainLooper()).postDelayed(this::routxRefreshSuggestions, 600);
            });
            row.addView(chip);
        }
    }

    private void routxDockSelect(int selectedLabelId) {
        int[] labels = {R.id.dock_terminal_label, R.id.dock_linux_label,
            R.id.dock_kaligpt_label, R.id.dock_osint_label, R.id.dock_settings_label};
        for (int id : labels) {
            TextView label = findViewById(id);
            if (label != null) label.setTextColor(id == selectedLabelId ? ROUTX_RED : Color.WHITE);
        }
    }

    /** Find a still-running session with the given name, or null. */
    private TerminalSession routxFindSession(String name) {
        if (mTermuxService == null) return null;
        List<TermuxSession> sessions = mTermuxService.getTermuxSessions();
        if (sessions == null) return null;
        for (TermuxSession termuxSession : sessions) {
            TerminalSession session = termuxSession.getTerminalSession();
            if (session != null && name.equals(session.mSessionName) && session.isRunning())
                return session;
        }
        return null;
    }

    /**
     * Switch to the named session if it is already running; otherwise create it
     * and, when command is non-null, type the command into it automatically
     * once its shell is up (visible in the terminal = live progress).
     */
    private void routxOpenSession(String name, String command) {
        if (mTermuxService == null || mTermuxTerminalSessionActivityClient == null) {
            showToast(getString(R.string.routx_dock_service_not_ready), true);
            return;
        }
        getDrawer().closeDrawers();
        TerminalSession existing = routxFindSession(name);
        if (existing != null) {
            mTermuxTerminalSessionActivityClient.setCurrentSession(existing);
            if (mTerminalView != null) mTerminalView.requestFocus();
            return;
        }
        if (ROUTX_SESSION_TERMINAL.equals(name)) {
            // Plain terminal: reuse any existing non-Kali/non-KaliGPT session
            // (including the initial unnamed one) instead of leaking a new
            // session every time the user comes back from Kali/KaliGPT/OSINT.
            List<TermuxSession> sessions = mTermuxService.getTermuxSessions();
            if (sessions != null) {
                for (TermuxSession termuxSession : sessions) {
                    TerminalSession session = termuxSession.getTerminalSession();
                    if (session != null && session.isRunning()
                            && !ROUTX_SESSION_KALI.equals(session.mSessionName)
                            && !ROUTX_SESSION_KALIGPT.equals(session.mSessionName)
                            && !ROUTX_SESSION_OSINT.equals(session.mSessionName)) {
                        mTermuxTerminalSessionActivityClient.setCurrentSession(session);
                        if (mTerminalView != null) mTerminalView.requestFocus();
                        return;
                    }
                }
            }
        }
        String workingDirectory = mProperties != null
            ? mProperties.getDefaultWorkingDirectory()
            : TermuxConstants.TERMUX_HOME_DIR_PATH;
        TermuxSession newTermuxSession = mTermuxService.createTermuxSession(
            null, null, null, workingDirectory, false, name);
        if (newTermuxSession == null) {
            showToast(getString(R.string.routx_dock_service_not_ready), true);
            return;
        }
        TerminalSession newSession = newTermuxSession.getTerminalSession();
        mTermuxTerminalSessionActivityClient.setCurrentSession(newSession);
        if (mTerminalView != null) mTerminalView.requestFocus();
        if (command != null) routxTypeCommand(newSession, command, 0);
    }

    /** Type a command into a fresh session, retrying until its shell process is running. */
    private void routxTypeCommand(TerminalSession session, String command, int attempt) {
        if (session == null) return;
        // TerminalSession.write() silently drops data until the shell process
        // exists (pid > 0), and isRunning() is already true at pid == 0, so
        // wait for a real pid instead of trusting isRunning().
        if (session.getPid() > 0) {
            byte[] data = (command + "\n").getBytes(StandardCharsets.UTF_8);
            session.write(data, 0, data.length);
        } else if (session.getPid() == -1 || attempt > 60) {
            showToast(getString(R.string.routx_dock_service_not_ready), true);
        } else {
            new Handler(Looper.getMainLooper()).postDelayed(
                () -> routxTypeCommand(session, command, attempt + 1), 500);
        }
    }

    /** Copy a bundled RoutX shell script (res/raw) to ~/.routx/, refreshed every tap. */
    private boolean routxWriteScript(int rawResId, String fileName) {
        try {
            File dir = new File(TermuxConstants.TERMUX_HOME_DIR, ".routx");
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            File out = new File(dir, fileName);
            try (InputStream in = getResources().openRawResource(rawResId);
                 FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) fos.write(buffer, 0, read);
            }
            //noinspection ResultOfMethodCallIgnored
            out.setExecutable(true, true);
            return true;
        } catch (Exception e) {
            Logger.logError("RoutX", "Failed to write script " + fileName + ": " + e.getMessage());
            return false;
        }
    }

    private boolean routxIsKaliInstalled() {
        File bin = TermuxConstants.TERMUX_BIN_PREFIX_DIR;
        File home = TermuxConstants.TERMUX_HOME_DIR;
        boolean launcher = new File(bin, "nethunter").exists()
            || new File(bin, "nh").exists();
        boolean rootfs = new File(home, "kali-arm64").isDirectory()
            || new File(home, "kali-armhf").isDirectory();
        // Both are required: a leftover partial rootfs directory alone must
        // not count as installed (the installer script recreates it).
        return launcher && rootfs;
    }

    private void routxOpenLinux() {
        if (routxFindSession(ROUTX_SESSION_KALI) != null) {
            routxOpenSession(ROUTX_SESSION_KALI, null);
            return;
        }
        if (routxIsKaliInstalled()) {
            // Already installed: Kali header + shell directly, no dialog.
            routxWriteScript(R.raw.routx_kali_launch, "kali-launch.sh");
            routxOpenSession(ROUTX_SESSION_KALI, "bash ~/.routx/kali-launch.sh");
            return;
        }
        // First time (or partial install): one clear confirmation, then the
        // bundled install script repairs base packages (pkg update/upgrade,
        // openssl/wget/curl verified actually executing, reinstall + curl/
        // python fallbacks), downloads and runs the OFFICIAL Kali
        // NetHunter Rootless installer unmodified (Kali Minimal
        // auto-answered), verifies the nh launcher, and opens Kali with
        // its header in the same session.
        new AlertDialog.Builder(this)
            .setTitle(R.string.routx_kali_install_title)
            .setMessage(R.string.routx_kali_install_message)
            .setPositiveButton(R.string.routx_kali_install_confirm, (dialog, which) -> {
                routxWriteScript(R.raw.routx_kali_launch, "kali-launch.sh");
                routxWriteScript(R.raw.routx_kali_install, "kali-install.sh");
                routxOpenSession(ROUTX_SESSION_KALI, "bash ~/.routx/kali-install.sh");
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private boolean routxIsKaliGptInstalled() {
        return new File(TermuxConstants.TERMUX_BIN_PREFIX_DIR, "kaligpt").exists();
    }

    private void routxOpenKaliGpt() {
        if (routxFindSession(ROUTX_SESSION_KALIGPT) != null) {
            routxOpenSession(ROUTX_SESSION_KALIGPT, null);
            return;
        }
        if (routxIsKaliGptInstalled()) {
            routxOpenSession(ROUTX_SESSION_KALIGPT, "kaligpt");
            return;
        }
        // KaliGPT by Krishna Dwivedi | SudoHopeX, SudoHopeX Non-Commercial
        // Software License 2025. Not bundled in RoutX: the official upstream
        // installer is fetched at runtime. No sudo (Termux has none); the user
        // enters their own API key in the terminal during --setup-keys.
        new AlertDialog.Builder(this)
            .setTitle(R.string.routx_kaligpt_install_title)
            .setMessage(R.string.routx_kaligpt_install_message)
            .setPositiveButton(R.string.routx_kaligpt_install_confirm, (dialog, which) -> {
                routxWriteScript(R.raw.routx_kaligpt_install, "kaligpt-install.sh");
                routxOpenSession(ROUTX_SESSION_KALIGPT, "bash ~/.routx/kaligpt-install.sh");
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }

    private boolean routxIsOsintInstalled() {
        return new File(TermuxConstants.TERMUX_HOME_DIR,
            ".routx/osint-venv/bin/sherlock").exists();
    }

    private void routxOpenOsint() {
        if (routxFindSession(ROUTX_SESSION_OSINT) != null) {
            routxOpenSession(ROUTX_SESSION_OSINT, null);
            return;
        }
        routxWriteScript(R.raw.routx_osint, "osint.sh");
        if (routxIsOsintInstalled()) {
            // Installed: warning + username prompt directly, no dialog.
            routxOpenSession(ROUTX_SESSION_OSINT, "bash ~/.routx/osint.sh");
            return;
        }
        // Sherlock (MIT) is fetched from PyPI at runtime into a private
        // venv, not bundled. Public profiles only; privacy warning is
        // shown in the dialog and again in the terminal before searching.
        new AlertDialog.Builder(this)
            .setTitle(R.string.routx_osint_install_title)
            .setMessage(R.string.routx_osint_install_message)
            .setPositiveButton(R.string.routx_osint_install_confirm, (dialog, which) ->
                routxOpenSession(ROUTX_SESSION_OSINT, "bash ~/.routx/osint.sh"))
            .setNegativeButton(android.R.string.cancel, null)
            .show();
    }


    // RoutX Tools sidebar. Future tools from reels/links Gyan sends are
    // added as ONE entry in routxTools() below (name, description, icon,
    // installed check, tap action); list, status and tap-to-install/run
    // behaviour come for free.
    private static final class RoutxTool {
        final String category; final String name; final String description; final int iconRes;
        final java.util.function.BooleanSupplier installed; final Runnable open;
        RoutxTool(String category, String name, String description, int iconRes,
                  java.util.function.BooleanSupplier installed, Runnable open) {
            this.category = category; this.name = name; this.description = description;
            this.iconRes = iconRes; this.installed = installed; this.open = open;
        }
    }

    private RoutxTool routxGenericTool(String category, String id, String name, String desc, int icon) {
        return new RoutxTool(category, name, desc, icon,
            () -> new File(TermuxConstants.TERMUX_HOME_DIR,
                ".routx/tools/" + id + ".installed").exists(),
            () -> routxOpenGenericTool(id, name));
    }

    private void routxOpenGenericTool(String id, String sessionName) {
        if (routxFindSession(sessionName) != null) {
            routxOpenSession(sessionName, null);
            return;
        }
        routxWriteScript(R.raw.routx_tool, "tool.sh");
        routxOpenSession(sessionName, "bash ~/.routx/tool.sh " + id);
    }

    private List<RoutxTool> routxTools() {
        int osint = R.drawable.ic_routx_osint;
        int net = R.drawable.ic_routx_network;
        int util = R.drawable.ic_routx_tools;
        return Arrays.asList(
            new RoutxTool("Linux", "Kali Linux", "NetHunter Rootless, no root",
                R.drawable.ic_routx_linux, this::routxIsKaliInstalled, this::routxOpenLinux),
            new RoutxTool("Linux", "KaliGPT", "AI security assistant, your own API key",
                R.drawable.ic_routx_kaligpt, this::routxIsKaliGptInstalled, this::routxOpenKaliGpt),
            routxGenericTool("Linux", "ubuntu", "Ubuntu", "Ubuntu via proot-distro, no root", R.drawable.ic_routx_linux),
            new RoutxTool("OSINT", "Sherlock", "Public username finder, educational use",
                osint, this::routxIsOsintInstalled, this::routxOpenOsint),
            routxGenericTool("OSINT", "nixsint", "NixSINT", "Username search across 600+ sites", osint),
            routxGenericTool("OSINT", "webosint", "WebOSINT", "Passive domain intelligence", osint),
            routxGenericTool("OSINT", "ipinfo", "IP Info", "Public IP address information", osint),
            routxGenericTool("OSINT", "helix", "Helix", "Verified username OSINT", osint),
            routxGenericTool("OSINT", "enola", "Enola", "Fast username hunting (Go)", osint),
            routxGenericTool("OSINT", "userscanner", "User-Scanner", "Username presence across sites", osint),
            routxGenericTool("OSINT", "blackbird", "Blackbird", "Username search, 600+ platforms", osint),
            routxGenericTool("OSINT", "mrholmes", "Mr.Holmes", "Username, phone and domain info", osint),
            routxGenericTool("OSINT", "recondog", "ReconDog", "Reconnaissance toolkit", osint),
            routxGenericTool("OSINT", "ghosttrack", "GhostTrack", "IP, phone and username lookup", osint),
            routxGenericTool("OSINT", "tookie", "Tookie-OSINT", "Social accounts from a username", osint),
            routxGenericTool("OSINT", "aliens", "Aliens Eye", "Username scanner, 800+ sites", osint),
            routxGenericTool("OSINT", "cbhunter", "CB UserHunter", "Find profiles by username", osint),
            routxGenericTool("OSINT", "oprecon", "OPRecon", "Phone and IP information", osint),
            routxGenericTool("OSINT", "phonextract", "PhoneXtract", "Phone number information", osint),
            routxGenericTool("OSINT", "phunter", "pHunter", "Phone number information", osint),
            routxGenericTool("OSINT", "phoneinfoga", "PhoneInfoga", "Phone number OSINT framework", osint),
            routxGenericTool("OSINT", "phonescope", "PhoneScope", "Phone number metadata: country, carrier, line type", osint),
            routxGenericTool("OSINT", "userfinder", "UserFinder", "Find usernames across networks", osint),
            routxGenericTool("OSINT", "userrecon", "UserRecon", "Find usernames across networks", osint),
            routxGenericTool("OSINT", "tikosint", "TikOSINT", "Public TikTok profile check", osint),
            new RoutxTool("Networking", "Nmap", "Port scan your own network", net,
                () -> routxBinExists("nmap"), () -> routxOpenNetTool("nmap", "Nmap")),
            new RoutxTool("Networking", "Netcat", "Check a TCP host and port", net,
                () -> routxBinExists("nc"), () -> routxOpenNetTool("netcat", "Netcat")),
            new RoutxTool("Networking", "Ping", "Check if a host replies", net,
                () -> routxBinExists("ping"), () -> routxOpenNetTool("ping", "Ping")),
            new RoutxTool("Networking", "Traceroute", "See the path to a host", net,
                () -> routxBinExists("traceroute"), () -> routxOpenNetTool("traceroute", "Traceroute")),
            new RoutxTool("Networking", "RustScan", "Fast port scan (Nmap fallback if unavailable)", net,
                () -> routxBinExists("rustscan"), () -> routxOpenNetTool("rustscan", "RustScan")),
            routxGenericTool("Networking", "dns", "DNS Lookup", "A, MX and TXT records", net),
            routxGenericTool("Networking", "httpx", "Httpx", "Probe your own websites", net),
            routxGenericTool("Networking", "subfinder", "Subfinder", "Subdomains of your own domain", net),
            routxGenericTool("Networking", "cloudflared", "Cloudflared", "Cloudflare Tunnel client", net),
            routxGenericTool("Networking", "wget", "Wget", "Download files from a URL", net),
            routxGenericTool("Security (own system)", "nikto", "Nikto", "Web server scan, your own site only", net),
            routxGenericTool("Security (own system)", "sqlmap", "SQLMap", "SQL injection test, your own app only", net),
            routxGenericTool("Security (own system)", "grim", "GRIM", "Website info, your own site only", net),
            routxGenericTool("Security (own system)", "webinfo", "WebInfo", "Domain information, your own site", net),
            routxGenericTool("Security (own system)", "websift", "WebSift", "Website OSINT, your own site", net),
            routxGenericTool("Security (own system)", "subdump", "Subdump", "Subdomains of your own domain", net),
            routxGenericTool("Security (own system)", "reconng", "Recon-ng", "Recon framework, authorized use", net),
            routxGenericTool("Security (own system)", "gitghost", "GitGhost", "Scan your own repo for exposed secrets", net),
            routxGenericTool("Utilities", "bottom", "Bottom", "System monitor (btm)", util),
            routxGenericTool("Utilities", "gnupg", "GnuPG", "Encrypt and sign files", util),
            routxGenericTool("Utilities", "htop", "Htop", "Process viewer", util),
            routxGenericTool("Utilities", "weather", "Weather", "City weather in terminal", util),
            routxGenericTool("Utilities", "fastfetch", "Fastfetch", "System information display", util),
            routxGenericTool("Utilities", "neofetch", "Neofetch", "System information display", util),
            routxGenericTool("Utilities", "cmatrix", "CMatrix", "Matrix rain in terminal", util),
            routxGenericTool("Utilities", "lolcat", "Lolcat", "Rainbow text", util),
            routxGenericTool("Programming", "python", "Python", "Python 3 interpreter", util),
            routxGenericTool("Utilities", "apache", "Apache", "Web server on your phone", util),
            routxGenericTool("Utilities", "encrypto", "Black Encrypto", "Text encryption and decryption", util),
            routxGenericTool("Utilities", "jarvis", "Jarvis Welcome", "Voice welcome message", util),
            routxGenericTool("Programming", "php", "PHP", "PHP interpreter and server", util)
            // Add future reel/link tools here, one entry each. No phishing,
            // bombing or brute-force tools.
        );
    }

    private boolean routxBinExists(String bin) {
        return new File(TermuxConstants.TERMUX_BIN_PREFIX_DIR, bin).exists();
    }

    private void routxOpenNetTool(String tool, String sessionName) {
        if (routxFindSession(sessionName) != null) {
            routxOpenSession(sessionName, null);
            return;
        }
        routxWriteScript(R.raw.routx_nettool, "nettool.sh");
        routxOpenSession(sessionName, "bash ~/.routx/nettool.sh " + tool);
    }

    private int routxDp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void routxRefreshToolsSidebar() {
        LinearLayout list = findViewById(R.id.routx_tools_list);
        if (list == null) return;
        list.removeAllViews();
        EditText searchView = findViewById(R.id.routx_tools_search);
        String query = searchView == null ? "" :
            searchView.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        String lastCategory = null;
        for (RoutxTool tool : routxTools()) {
            if (!query.isEmpty()
                && !tool.name.toLowerCase(java.util.Locale.ROOT).contains(query)
                && !tool.description.toLowerCase(java.util.Locale.ROOT).contains(query)
                && !tool.category.toLowerCase(java.util.Locale.ROOT).contains(query)) continue;
            if (!tool.category.equals(lastCategory)) {
                lastCategory = tool.category;
                TextView header = new TextView(this);
                header.setText(tool.category.toUpperCase(java.util.Locale.ROOT));
                header.setTextColor(ROUTX_RED); header.setTextSize(13);
                header.setTypeface(header.getTypeface(), android.graphics.Typeface.BOLD);
                header.setPadding(routxDp(4), routxDp(14), routxDp(4), routxDp(8));
                list.addView(header);
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(routxDp(10), routxDp(12), routxDp(10), routxDp(12));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = routxDp(8);
            row.setLayoutParams(rowParams);
            android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
            bg.setColor(Color.parseColor("#FF161616"));
            bg.setCornerRadius(routxDp(14));
            bg.setStroke(routxDp(1), Color.parseColor("#FF2A2A"));
            row.setBackground(bg);
            row.setClickable(true); row.setFocusable(true);
            ImageView icon = new ImageView(this);
            icon.setImageResource(tool.iconRes);
            LinearLayout.LayoutParams iconParams =
                new LinearLayout.LayoutParams(routxDp(34), routxDp(34));
            iconParams.rightMargin = routxDp(12);
            icon.setLayoutParams(iconParams);
            row.addView(icon);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView name = new TextView(this);
            name.setText(tool.name); name.setTextColor(Color.WHITE); name.setTextSize(16);
            name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
            texts.addView(name);
            TextView desc = new TextView(this);
            desc.setText(tool.description);
            desc.setTextColor(Color.parseColor("#FFBBBBBB")); desc.setTextSize(12);
            texts.addView(desc);
            TextView status = new TextView(this);
            boolean installed = tool.installed.getAsBoolean();
            status.setText(installed
                ? R.string.routx_tool_installed : R.string.routx_tool_not_installed);
            status.setTextColor(installed ? Color.parseColor("#FF4ADE80") : ROUTX_RED);
            status.setTextSize(12);
            texts.addView(status);
            row.addView(texts);
            row.setOnClickListener(v -> { getDrawer().closeDrawers(); tool.open.run(); });
            list.addView(row);
        }
    }

    @SuppressLint("RtlHardcoded")
    @Override
    public void onBackPressed() {
        if (getDrawer().isDrawerOpen(Gravity.LEFT) || getDrawer().isDrawerOpen(Gravity.END)) {
            getDrawer().closeDrawers();
        } else {
            finishActivityIfNotFinishing();
        }
    }

    public void finishActivityIfNotFinishing() {
        // prevent duplicate calls to finish() if called from multiple places
        if (!TermuxActivity.this.isFinishing()) {
            finish();
        }
    }

    /** Show a toast and dismiss the last one if still visible. */
    public void showToast(String text, boolean longDuration) {
        if (text == null || text.isEmpty()) return;
        if (mLastToast != null) mLastToast.cancel();
        mLastToast = Toast.makeText(TermuxActivity.this, text, longDuration ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT);
        mLastToast.setGravity(Gravity.TOP, 0, 0);
        mLastToast.show();
    }



    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenuInfo menuInfo) {
        TerminalSession currentSession = getCurrentSession();
        if (currentSession == null) return;

        boolean autoFillEnabled = mTerminalView.isAutoFillEnabled();

        menu.add(Menu.NONE, CONTEXT_MENU_SELECT_URL_ID, Menu.NONE, R.string.action_select_url);
        menu.add(Menu.NONE, CONTEXT_MENU_SHARE_TRANSCRIPT_ID, Menu.NONE, R.string.action_share_transcript);
        if (!DataUtils.isNullOrEmpty(mTerminalView.getStoredSelectedText()))
            menu.add(Menu.NONE, CONTEXT_MENU_SHARE_SELECTED_TEXT, Menu.NONE, R.string.action_share_selected_text);
        if (autoFillEnabled)
            menu.add(Menu.NONE, CONTEXT_MENU_AUTOFILL_USERNAME, Menu.NONE, R.string.action_autofill_username);
        if (autoFillEnabled)
            menu.add(Menu.NONE, CONTEXT_MENU_AUTOFILL_PASSWORD, Menu.NONE, R.string.action_autofill_password);
        menu.add(Menu.NONE, CONTEXT_MENU_RESET_TERMINAL_ID, Menu.NONE, R.string.action_reset_terminal);
        menu.add(Menu.NONE, CONTEXT_MENU_KILL_PROCESS_ID, Menu.NONE, getResources().getString(R.string.action_kill_process, getCurrentSession().getPid())).setEnabled(currentSession.isRunning());
        menu.add(Menu.NONE, CONTEXT_MENU_STYLING_ID, Menu.NONE, R.string.action_style_terminal);
        menu.add(Menu.NONE, CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON, Menu.NONE, R.string.action_toggle_keep_screen_on).setCheckable(true).setChecked(mPreferences.shouldKeepScreenOn());
        menu.add(Menu.NONE, CONTEXT_MENU_HELP_ID, Menu.NONE, R.string.action_open_help);
        menu.add(Menu.NONE, CONTEXT_MENU_SETTINGS_ID, Menu.NONE, R.string.action_open_settings);
        menu.add(Menu.NONE, CONTEXT_MENU_REPORT_ID, Menu.NONE, R.string.action_report_issue);
    }

    /** Hook system menu to show context menu instead. */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        mTerminalView.showContextMenu();
        return false;
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        TerminalSession session = getCurrentSession();

        switch (item.getItemId()) {
            case CONTEXT_MENU_SELECT_URL_ID:
                mTermuxTerminalViewClient.showUrlSelection();
                return true;
            case CONTEXT_MENU_SHARE_TRANSCRIPT_ID:
                mTermuxTerminalViewClient.shareSessionTranscript();
                return true;
            case CONTEXT_MENU_SHARE_SELECTED_TEXT:
                mTermuxTerminalViewClient.shareSelectedText();
                return true;
            case CONTEXT_MENU_AUTOFILL_USERNAME:
                mTerminalView.requestAutoFillUsername();
                return true;
            case CONTEXT_MENU_AUTOFILL_PASSWORD:
                mTerminalView.requestAutoFillPassword();
                return true;
            case CONTEXT_MENU_RESET_TERMINAL_ID:
                onResetTerminalSession(session);
                return true;
            case CONTEXT_MENU_KILL_PROCESS_ID:
                showKillSessionDialog(session);
                return true;
            case CONTEXT_MENU_STYLING_ID:
                showStylingDialog();
                return true;
            case CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON:
                toggleKeepScreenOn();
                return true;
            case CONTEXT_MENU_HELP_ID:
                ActivityUtils.startActivity(this, new Intent(this, HelpActivity.class));
                return true;
            case CONTEXT_MENU_SETTINGS_ID:
                ActivityUtils.startActivity(this, new Intent(this, SettingsActivity.class));
                return true;
            case CONTEXT_MENU_REPORT_ID:
                mTermuxTerminalViewClient.reportIssueFromTranscript();
                return true;
            default:
                return super.onContextItemSelected(item);
        }
    }

    @Override
    public void onContextMenuClosed(Menu menu) {
        super.onContextMenuClosed(menu);
        // onContextMenuClosed() is triggered twice if back button is pressed to dismiss instead of tap for some reason
        mTerminalView.onContextMenuClosed(menu);
    }

    private void showKillSessionDialog(TerminalSession session) {
        if (session == null) return;

        final AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setIcon(android.R.drawable.ic_dialog_alert);
        b.setMessage(R.string.title_confirm_kill_process);
        b.setPositiveButton(android.R.string.yes, (dialog, id) -> {
            dialog.dismiss();
            session.finishIfRunning();
        });
        b.setNegativeButton(android.R.string.no, null);
        b.show();
    }

    private void onResetTerminalSession(TerminalSession session) {
        if (session != null) {
            session.reset();
            showToast(getResources().getString(R.string.msg_terminal_reset), true);

            if (mTermuxTerminalSessionActivityClient != null)
                mTermuxTerminalSessionActivityClient.onResetTerminalSession();
        }
    }

    private void showStylingDialog() {
        Intent stylingIntent = new Intent();
        stylingIntent.setClassName(TermuxConstants.TERMUX_STYLING_PACKAGE_NAME, TermuxConstants.TERMUX_STYLING_APP.TERMUX_STYLING_ACTIVITY_NAME);
        try {
            startActivity(stylingIntent);
        } catch (ActivityNotFoundException | IllegalArgumentException e) {
            // The startActivity() call is not documented to throw IllegalArgumentException.
            // However, crash reporting shows that it sometimes does, so catch it here.
            new AlertDialog.Builder(this).setMessage(getString(R.string.error_styling_not_installed))
                .setPositiveButton(R.string.action_styling_install,
                    (dialog, which) -> ActivityUtils.startActivity(this, new Intent(Intent.ACTION_VIEW, Uri.parse(TermuxConstants.TERMUX_STYLING_FDROID_PACKAGE_URL))))
                .setNegativeButton(android.R.string.cancel, null).show();
        }
    }
    private void toggleKeepScreenOn() {
        if (mTerminalView.getKeepScreenOn()) {
            mTerminalView.setKeepScreenOn(false);
            mPreferences.setKeepScreenOn(false);
        } else {
            mTerminalView.setKeepScreenOn(true);
            mPreferences.setKeepScreenOn(true);
        }
    }



    /**
     * For processes to access primary external storage (/sdcard, /storage/emulated/0, ~/storage/shared),
     * termux needs to be granted legacy WRITE_EXTERNAL_STORAGE or MANAGE_EXTERNAL_STORAGE permissions
     * if targeting targetSdkVersion 30 (android 11) and running on sdk 30 (android 11) and higher.
     */
    public void requestStoragePermission(boolean isPermissionCallback) {
        new Thread() {
            @Override
            public void run() {
                // Do not ask for permission again
                int requestCode = isPermissionCallback ? -1 : PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION;

                // If permission is granted, then also setup storage symlinks.
                if(PermissionUtils.checkAndRequestLegacyOrManageExternalStoragePermission(
                    TermuxActivity.this, requestCode, !isPermissionCallback)) {
                    if (isPermissionCallback)
                        Logger.logInfoAndShowToast(TermuxActivity.this, LOG_TAG,
                            getString(com.termux.shared.R.string.msg_storage_permission_granted_on_request));

                    TermuxInstaller.setupStorageSymlinks(TermuxActivity.this);
                } else {
                    if (isPermissionCallback)
                        Logger.logInfoAndShowToast(TermuxActivity.this, LOG_TAG,
                            getString(com.termux.shared.R.string.msg_storage_permission_not_granted_on_request));
                }
            }
        }.start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Logger.logVerbose(LOG_TAG, "onActivityResult: requestCode: " + requestCode + ", resultCode: "  + resultCode + ", data: "  + IntentUtils.getIntentString(data));
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        Logger.logVerbose(LOG_TAG, "onRequestPermissionsResult: requestCode: " + requestCode + ", permissions: "  + Arrays.toString(permissions) + ", grantResults: "  + Arrays.toString(grantResults));
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true);
        }
    }



    public int getNavBarHeight() {
        return mNavBarHeight;
    }

    public TermuxActivityRootView getTermuxActivityRootView() {
        return mTermuxActivityRootView;
    }

    public View getTermuxActivityBottomSpaceView() {
        return mTermuxActivityBottomSpaceView;
    }

    public ExtraKeysView getExtraKeysView() {
        return mExtraKeysView;
    }

    public TermuxTerminalExtraKeys getTermuxTerminalExtraKeys() {
        return mTermuxTerminalExtraKeys;
    }

    public void setExtraKeysView(ExtraKeysView extraKeysView) {
        mExtraKeysView = extraKeysView;
    }

    public DrawerLayout getDrawer() {
        return (DrawerLayout) findViewById(R.id.drawer_layout);
    }


    public ViewPager getTerminalToolbarViewPager() {
        return (ViewPager) findViewById(R.id.terminal_toolbar_view_pager);
    }

    public float getTerminalToolbarDefaultHeight() {
        return mTerminalToolbarDefaultHeight;
    }

    public boolean isTerminalViewSelected() {
        return getTerminalToolbarViewPager().getCurrentItem() == 0;
    }

    public boolean isTerminalToolbarTextInputViewSelected() {
        return getTerminalToolbarViewPager().getCurrentItem() == 1;
    }


    public void termuxSessionListNotifyUpdated() {
        mTermuxSessionListViewController.notifyDataSetChanged();
    }

    public boolean isVisible() {
        return mIsVisible;
    }

    public boolean isOnResumeAfterOnCreate() {
        return mIsOnResumeAfterOnCreate;
    }

    public boolean isActivityRecreated() {
        return mIsActivityRecreated;
    }



    public TermuxService getTermuxService() {
        return mTermuxService;
    }

    public TerminalView getTerminalView() {
        return mTerminalView;
    }

    public TermuxTerminalViewClient getTermuxTerminalViewClient() {
        return mTermuxTerminalViewClient;
    }

    public TermuxTerminalSessionActivityClient getTermuxTerminalSessionClient() {
        return mTermuxTerminalSessionActivityClient;
    }

    @Nullable
    public TerminalSession getCurrentSession() {
        if (mTerminalView != null)
            return mTerminalView.getCurrentSession();
        else
            return null;
    }

    public TermuxAppSharedPreferences getPreferences() {
        return mPreferences;
    }

    public TermuxAppSharedProperties getProperties() {
        return mProperties;
    }




    public static void updateTermuxActivityStyling(Context context, boolean recreateActivity) {
        // Make sure that terminal styling is always applied.
        Intent stylingIntent = new Intent(TERMUX_ACTIVITY.ACTION_RELOAD_STYLE);
        stylingIntent.putExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, recreateActivity);
        context.sendBroadcast(stylingIntent);
    }

    private void registerTermuxActivityBroadcastReceiver() {
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_NOTIFY_APP_CRASH);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_RELOAD_STYLE);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS);

        registerReceiver(mTermuxActivityBroadcastReceiver, intentFilter);
    }

    private void unregisterTermuxActivityBroadcastReceiver() {
        unregisterReceiver(mTermuxActivityBroadcastReceiver);
    }

    private void fixTermuxActivityBroadcastReceiverIntent(Intent intent) {
        if (intent == null) return;

        String extraReloadStyle = intent.getStringExtra(TERMUX_ACTIVITY.EXTRA_RELOAD_STYLE);
        if ("storage".equals(extraReloadStyle)) {
            intent.removeExtra(TERMUX_ACTIVITY.EXTRA_RELOAD_STYLE);
            intent.setAction(TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS);
        }
    }

    class TermuxActivityBroadcastReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;

            if (mIsVisible) {
                fixTermuxActivityBroadcastReceiverIntent(intent);

                switch (intent.getAction()) {
                    case TERMUX_ACTIVITY.ACTION_NOTIFY_APP_CRASH:
                        Logger.logDebug(LOG_TAG, "Received intent to notify app crash");
                        TermuxCrashUtils.notifyAppCrashFromCrashLogFile(context, LOG_TAG);
                        return;
                    case TERMUX_ACTIVITY.ACTION_RELOAD_STYLE:
                        Logger.logDebug(LOG_TAG, "Received intent to reload styling");
                        reloadActivityStyling(intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, true));
                        return;
                    case TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS:
                        Logger.logDebug(LOG_TAG, "Received intent to request storage permissions");
                        requestStoragePermission(false);
                        return;
                    default:
                }
            }
        }
    }

    private void reloadActivityStyling(boolean recreateActivity) {
        if (mProperties != null) {
            reloadProperties();

            if (mExtraKeysView != null) {
                mExtraKeysView.setButtonTextAllCaps(mProperties.shouldExtraKeysTextBeAllCaps());
                mExtraKeysView.reload(mTermuxTerminalExtraKeys.getExtraKeysInfo(), mTerminalToolbarDefaultHeight);
            }

            // Update NightMode.APP_NIGHT_MODE
            TermuxThemeUtils.setAppNightMode(mProperties.getNightMode());
        }

        setMargins();
        setTerminalToolbarHeight();

        FileReceiverActivity.updateFileReceiverActivityComponentsState(this);

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onReloadActivityStyling();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onReloadActivityStyling();

        // To change the activity and drawer theme, activity needs to be recreated.
        // It will destroy the activity, including all stored variables and views, and onCreate()
        // will be called again. Extra keys input text, terminal sessions and transcripts will be preserved.
        if (recreateActivity) {
            Logger.logDebug(LOG_TAG, "Recreating activity");
            TermuxActivity.this.recreate();
        }
    }



    public static void startTermuxActivity(@NonNull final Context context) {
        ActivityUtils.startActivity(context, newInstance(context));
    }

    public static Intent newInstance(@NonNull final Context context) {
        Intent intent = new Intent(context, TermuxActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

}
