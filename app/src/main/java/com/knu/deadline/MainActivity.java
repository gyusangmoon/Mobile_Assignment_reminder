package com.knu.deadline;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.bottomnavigation.BottomNavigationView;

/** 하단 탭(홈 · 과제 · 강의 · 타이머 · 통계)으로 화면을 오가는 메인 화면. */
public class MainActivity extends AppCompatActivity {
    public static final String EXTRA_TAB = "tab";
    public static final String EXTRA_TASK_ID = "task_id";
    public static final String EXTRA_AUTO_START = "auto_start";

    public static final int TAB_HOME = 0;
    public static final int TAB_TASKS = 1;
    public static final int TAB_LECTURES = 2;
    public static final int TAB_TIMER = 3;
    public static final int TAB_STATS = 4;

    private static final String[] TAGS = {"home", "tasks", "lectures", "timer", "stats"};
    private static final int[] NAV_IDS = {R.id.nav_home, R.id.nav_tasks, R.id.nav_lectures,
            R.id.nav_timer, R.id.nav_stats};
    private static final String STATE_TAB = "current_tab";

    private BottomNavigationView nav;
    private int current = TAB_HOME;

    private final ActivityResultLauncher<String> notifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Toast.makeText(this, "알림 권한이 없으면 마감·타이머 알림을 받을 수 없습니다",
                        Toast.LENGTH_LONG).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Notifications.createChannels(this);
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }

        nav = findViewById(R.id.bottom_nav);
        nav.setOnItemSelectedListener(item -> {
            for (int i = 0; i < NAV_IDS.length; i++) {
                if (NAV_IDS[i] == item.getItemId()) showTab(i);
            }
            return true;
        });
        nav.setOnItemReselectedListener(item -> showTab(current));

        int tab = savedInstanceState != null ? savedInstanceState.getInt(STATE_TAB, TAB_HOME) : TAB_HOME;
        if (tab < 0 || tab >= TAGS.length) tab = TAB_HOME;
        selectTab(tab);
        if (savedInstanceState == null) handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        TimerState.checkFinished(this);          // 알람을 놓쳤어도 끝난 타이머를 정리
        ReminderScheduler.updatePeriodicSync(this);
        ReminderScheduler.syncNowIfStale(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, current);
    }

    /** 알림이나 과제 상세의 '집중 시작'으로 들어왔을 때 해당 탭을 연다. */
    private void handleIntent(Intent intent) {
        if (intent == null || !intent.hasExtra(EXTRA_TAB)) return;
        int tab = intent.getIntExtra(EXTRA_TAB, TAB_HOME);
        if (tab < 0 || tab >= TAGS.length) tab = TAB_HOME;
        if (tab == TAB_TIMER) {
            openTimer(intent.getLongExtra(EXTRA_TASK_ID, -1),
                    intent.getBooleanExtra(EXTRA_AUTO_START, false));
        } else {
            selectTab(tab);
        }
        intent.removeExtra(EXTRA_TAB); // 화면 회전 등으로 다시 처리되지 않게
    }

    /**
     * 타이머 탭으로 이동한다.
     * @param taskId    집중할 과제 (-1 이면 그대로)
     * @param autoStart true 면 바로 집중 타이머 시작 (휴식 중이었다면 집중 모드로 바꿔서 시작)
     */
    public void openTimer(long taskId, boolean autoStart) {
        if (taskId >= 0) TimerState.setTask(this, taskId);
        if (autoStart) {
            TimerState s = TimerState.load(this);
            if (!s.running) {
                if (!s.isFocus()) TimerState.reset(this);
                TimerState.start(this);
            }
        }
        selectTab(TAB_TIMER);
    }

    public void selectTab(int tab) {
        if (nav.getSelectedItemId() != NAV_IDS[tab]) {
            nav.setSelectedItemId(NAV_IDS[tab]); // 리스너가 showTab 호출
        } else {
            showTab(tab);
        }
    }

    private void showTab(int tab) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();
        Fragment target = null;
        for (int i = 0; i < TAGS.length; i++) {
            Fragment f = fm.findFragmentByTag(TAGS[i]);
            if (i == tab) {
                if (f == null) {
                    f = createTab(i);
                    tx.add(R.id.container, f, TAGS[i]);
                } else {
                    tx.show(f);
                }
                target = f;
            } else if (f != null) {
                tx.hide(f);
            }
        }
        tx.commitNowAllowingStateLoss();
        current = tab;
        // 이미 보이던 탭을 다시 누른 경우에도 최신 상태로
        if (target instanceof TabFragment && target.isResumed()) ((TabFragment) target).refresh();
    }

    private static Fragment createTab(int tab) {
        switch (tab) {
            case TAB_TASKS: return TaskListFragment.newInstance(Task.KIND_TASK);
            case TAB_LECTURES: return TaskListFragment.newInstance(Task.KIND_VIDEO);
            case TAB_TIMER: return new TimerFragment();
            case TAB_STATS: return new StatsFragment();
            default: return new HomeFragment();
        }
    }
}
