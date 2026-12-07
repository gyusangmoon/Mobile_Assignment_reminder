package com.knu.deadline;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/** 과제별 마감 전 알림 예약과 (선택) Canvas 주기 동기화를 관리. */
public final class ReminderScheduler {
    /** 마감 몇 시간 전에 알릴지. */
    static final int[] HOURS_BEFORE = {24, 3, 1};
    static final String TAG_REMINDER = "reminder";
    private static final String SYNC_WORK = "canvas_sync";

    private ReminderScheduler() {}

    /** Canvas 토큰이 있으면 1시간마다 동기화, 없으면 취소. */
    public static void updatePeriodicSync(Context ctx) {
        WorkManager wm = WorkManager.getInstance(ctx);
        if (Store.getToken(ctx) == null) {
            wm.cancelUniqueWork(SYNC_WORK);
            return;
        }
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(SyncWorker.class, 1, TimeUnit.HOURS)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        wm.enqueueUniquePeriodicWork(SYNC_WORK, ExistingPeriodicWorkPolicy.KEEP, req);
    }

    /** 앱을 열 때: 마지막 동기화가 30분 넘게 지났으면 바로 한 번 가져온다 (새 영상강의 빨리 알림). */
    public static void syncNowIfStale(Context ctx) {
        if (Store.getToken(ctx) == null) return;
        if (System.currentTimeMillis() - Store.lastSync(ctx) < TimeUnit.MINUTES.toMillis(30)) return;
        OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(ctx).enqueueUniqueWork(SYNC_WORK + "_now", ExistingWorkPolicy.KEEP, req);
    }

    /** 과제가 추가·수정·삭제·완료될 때마다 호출: 기존 예약을 지우고 미완료 과제만 다시 예약. */
    public static void reschedule(Context ctx) {
        WorkManager wm = WorkManager.getInstance(ctx);
        wm.cancelAllWorkByTag(TAG_REMINDER);
        long now = System.currentTimeMillis();
        for (Task task : AppDb.get(ctx).getTasks()) {
            if (task.completed || !Courses.alarmsOn(ctx, task.subject)) continue;
            for (int h : HOURS_BEFORE) {
                long fireAt = task.dueAt - TimeUnit.HOURS.toMillis(h);
                if (fireAt <= now) continue;
                Data data = new Data.Builder()
                        .putLong(ReminderWorker.KEY_ID, task.id)
                        .putInt(ReminderWorker.KEY_HOURS, h)
                        .build();
                OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(ReminderWorker.class)
                        .setInitialDelay(fireAt - now, TimeUnit.MILLISECONDS)
                        .setInputData(data)
                        .addTag(TAG_REMINDER)
                        .build();
                wm.enqueueUniqueWork("rem_" + task.id + "_" + h, ExistingWorkPolicy.REPLACE, req);
            }
        }
    }
}
