package com.knu.deadline;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** 예약된 시각에 깨어나, 아직 미완료인 과제면 마감 알림을 띄운다. */
public class ReminderWorker extends Worker {
    static final String KEY_ID = "id";
    static final String KEY_HOURS = "hours";

    public ReminderWorker(@NonNull Context ctx, @NonNull WorkerParameters params) {
        super(ctx, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        long id = getInputData().getLong(KEY_ID, -1);
        int hours = getInputData().getInt(KEY_HOURS, 0);
        Task task = id < 0 ? null : AppDb.get(ctx).getTask(id);
        if (task == null || task.completed || task.dueAt <= System.currentTimeMillis()
                || !Courses.alarmsOn(ctx, task.subject)) {
            return Result.success();
        }
        Notifications.showDeadline(ctx, task, hours >= 24 ? (hours / 24) + "일" : hours + "시간");
        return Result.success();
    }
}
