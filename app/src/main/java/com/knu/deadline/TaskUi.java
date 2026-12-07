package com.knu.deadline;

import android.content.Context;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

/** 여러 화면에서 같이 쓰는 표시 규칙. */
public final class TaskUi {
    private TaskUi() {}

    /** D-Day 배지: 오늘/내일 빨강, 3일 이내 주황, 그 외 기본, 완료·지남은 회색. */
    public static void bindDday(TextView badge, Task t) {
        Context ctx = badge.getContext();
        int color;
        String text;
        int d = t.dDay();
        if (t.completed) {
            text = t.isVideo() ? "시청 완료" : "완료";
            color = R.color.muted;
        } else if (t.dueAt <= System.currentTimeMillis()) {
            text = d == 0 ? "마감됨" : Format.dDay(t.dueAt);
            color = R.color.muted;
        } else {
            text = Format.dDay(t.dueAt);
            color = d <= 1 ? R.color.urgent : d <= 3 ? R.color.soon : R.color.text_main;
        }
        badge.setText(text);
        badge.setTextColor(ContextCompat.getColor(ctx, color));
    }
}
