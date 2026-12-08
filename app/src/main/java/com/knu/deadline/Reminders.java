package com.knu.deadline;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/**
 * 알림 담당: 마감 전 알림 예약(WorkManager), LMS 주기 동기화 예약, 상태표시줄 알림 띄우기.
 * (예전 ReminderScheduler + ReminderWorker + Notifications 를 하나로 합침)
 */
public final class Reminders {
    private Reminders() {}

    // ═══════════ 예약 ═══════════

    /** 마감 몇 시간 전에 알릴지. */
    static final int[] HOURS_BEFORE = {24, 3, 1};
    static final String TAG_REMINDER = "reminder";
    private static final String SYNC_WORK = "canvas_sync";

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
            if (task.completed || !Store.alarmsOn(ctx, task.subject)) continue;
            for (int h : HOURS_BEFORE) {
                long fireAt = task.dueAt - TimeUnit.HOURS.toMillis(h);
                if (fireAt <= now) continue;
                Data data = new Data.Builder()
                        .putLong(Worker.KEY_ID, task.id)
                        .putInt(Worker.KEY_HOURS, h)
                        .build();
                OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(Worker.class)
                        .setInitialDelay(fireAt - now, TimeUnit.MILLISECONDS)
                        .setInputData(data)
                        .addTag(TAG_REMINDER)
                        .build();
                wm.enqueueUniqueWork("rem_" + task.id + "_" + h, ExistingWorkPolicy.REPLACE, req);
            }
        }
    }

    // ═══════════ 상태표시줄 알림 ═══════════

    public static final String CHANNEL_DEADLINE = "deadlines";
    public static final String CHANNEL_LMS = "lms_new";

    public static void createChannels(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        NotificationChannel deadline = new NotificationChannel(CHANNEL_DEADLINE,
                "마감 알림", NotificationManager.IMPORTANCE_HIGH);
        deadline.setDescription("과제 마감이 다가오면 알려 줍니다");
        nm.createNotificationChannel(deadline);

        NotificationChannel lms = new NotificationChannel(CHANNEL_LMS,
                "새 과제·영상강의 알림", NotificationManager.IMPORTANCE_HIGH);
        lms.setDescription("LMS에 새 과제나 영상강의가 올라오면 알려 줍니다");
        nm.createNotificationChannel(lms);
    }

    /** 새 영상강의 알림. 누르면 강의 탭으로 연결. */
    public static void showNewVideos(Context ctx, java.util.List<Task> videos) {
        showNew(ctx, videos, true);
    }

    /** 새 과제 알림. 누르면 과제 탭으로 연결. */
    public static void showNewTasks(Context ctx, java.util.List<Task> tasks) {
        showNew(ctx, tasks, false);
    }

    private static void showNew(Context ctx, java.util.List<Task> items, boolean video) {
        if (!allowed(ctx) || items.isEmpty()) return;
        createChannels(ctx);

        Task first = items.get(0);
        Intent open = new Intent(ctx, MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, video ? MainActivity.TAB_LECTURES : MainActivity.TAB_TASKS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int id = video ? 3 : 4; // 영상·과제 알림은 따로 쌓이게
        PendingIntent pi = PendingIntent.getActivity(ctx, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String what = video ? "🎬 새 영상강의" : "📝 새 과제";
        String title = items.size() == 1 ? what + "가 올라왔어요" : what + " " + items.size() + "개";
        StringBuilder big = new StringBuilder();
        for (Task v : items) {
            if (big.length() > 0) big.append('\n');
            big.append("• ").append(v.subject.isEmpty() ? "" : "[" + v.subject + "] ").append(v.title)
                    .append(" (~").append(Format.dateTime(v.dueAt)).append(")");
        }
        String text = (first.subject.isEmpty() ? "" : "[" + first.subject + "] ") + first.title
                + (items.size() > 1 ? " 외 " + (items.size() - 1) + "개" : "");

        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_LMS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true);
        NotificationManagerCompat.from(ctx).notify(id, b.build());
    }

    private static boolean allowed(Context ctx) {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * 과제 하나에 대한 알림 (마감 N시간 전 알림, 직접 등록 알림이 같이 씀).
     * title = 알림 제목. 누르면 과제 탭(영상이면 강의 탭)이 열린다.
     */
    public static void showDeadline(Context ctx, Task task, String title) {
        if (!allowed(ctx)) return;
        createChannels(ctx);

        Intent open = new Intent(ctx, MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, task.isVideo() ? MainActivity.TAB_LECTURES : MainActivity.TAB_TASKS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, (int) task.id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String text = task.title + (task.subject.isEmpty() ? "" : " · " + task.subject);

        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_DEADLINE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        text + "\n마감: " + Format.dateTime(task.dueAt)))
                .setWhen(task.dueAt)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true);
        NotificationManagerCompat.from(ctx).notify(1000 + (int) task.id, b.build());
    }

    // ═══════════ 예약된 시각에 깨어나는 작업 ═══════════

    /** 예약된 시각에 깨어나, 아직 미완료인 과제면 마감 알림을 띄운다. */
    public static class Worker extends androidx.work.Worker {
        static final String KEY_ID = "id";
        static final String KEY_HOURS = "hours";

        public Worker(@NonNull Context ctx, @NonNull WorkerParameters params) {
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
                    || !Store.alarmsOn(ctx, task.subject)) {
                return Result.success();
            }
            String when = hours >= 24 ? (hours / 24) + "일" : hours + "시간";
            showDeadline(ctx, task, "⏰ 마감 " + when + " 전");
            return Result.success();
        }
    }
}
