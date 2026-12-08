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

/** 하단 탭(홈 · 과제 · 강의)으로 화면을 오가는 메인 화면. */
public class MainActivity extends AppCompatActivity {
    public static final String EXTRA_TAB = "tab";

    public static final int TAB_HOME = 0;
    public static final int TAB_TASKS = 1;
    public static final int TAB_LECTURES = 2;

    private static final String[] TAGS = {"home", "tasks", "lectures"};
    private static final int[] NAV_IDS = {R.id.nav_home, R.id.nav_tasks, R.id.nav_lectures};
    private static final String STATE_TAB = "current_tab";

    private BottomNavigationView nav;
    private int current = TAB_HOME;

    private final ActivityResultLauncher<String> notifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Toast.makeText(this, "알림 권한이 없으면 마감·새 영상강의 알림을 받을 수 없습니다",
                        Toast.LENGTH_LONG).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Reminders.createChannels(this);
        Reminders.reschedule(this); // 마감 알림 예약을 최신 상태로 (클래스 이름이 바뀌어도 다시 예약)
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
        Reminders.updatePeriodicSync(this);
        Reminders.syncNowIfStale(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, current);
    }

    /** 알림을 눌러 들어왔을 때 해당 탭을 연다. */
    private void handleIntent(Intent intent) {
        if (intent == null || !intent.hasExtra(EXTRA_TAB)) return;
        int tab = intent.getIntExtra(EXTRA_TAB, TAB_HOME);
        if (tab < 0 || tab >= TAGS.length) tab = TAB_HOME;
        selectTab(tab);
        intent.removeExtra(EXTRA_TAB); // 화면 회전 등으로 다시 처리되지 않게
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
            default: return new HomeFragment();
        }
    }

    /** 하단 탭 화면의 공통 부모: 화면이 다시 보일 때마다 refresh()로 최신 데이터를 그린다. */
    public abstract static class TabFragment extends Fragment {

        /** DB/상태를 다시 읽어 화면을 갱신. */
        public abstract void refresh();

        @Override
        public void onResume() {
            super.onResume();
            if (!isHidden()) refresh();
        }

        @Override
        public void onHiddenChanged(boolean hidden) {
            super.onHiddenChanged(hidden);
            if (!hidden && isResumed()) refresh();
        }

        protected MainActivity main() {
            return (MainActivity) requireActivity();
        }
    }
}
