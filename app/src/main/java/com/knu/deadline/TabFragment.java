package com.knu.deadline;

import androidx.fragment.app.Fragment;

/** 하단 탭 화면의 공통 부모: 화면이 다시 보일 때마다 refresh()로 최신 데이터를 그린다. */
public abstract class TabFragment extends Fragment {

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
