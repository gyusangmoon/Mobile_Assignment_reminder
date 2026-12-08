package com.knu.deadline;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

public final class Notifications {
    public static final String CHANNEL_DEADLINE = "deadlines";
    public static final String CHANNEL_LMS = "lms_new";

    private Notifications() {}

    public static void createChannels(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        NotificationChannel deadline = new NotificationChannel(CHANNEL_DEADLINE,
                ctx.getString(R.string.channel_deadline), NotificationManager.IMPORTANCE_HIGH);
        deadline.setDescription("과제 마감이 다가오면 알려 줍니다");
        nm.createNotificationChannel(deadline);

        NotificationChannel lms = new NotificationChannel(CHANNEL_LMS,
                ctx.getString(R.string.channel_lms), NotificationManager.IMPORTANCE_HIGH);
        lms.setDescription("LMS에 새 과제나 영상강의가 올라오면 알려 줍니다");
        nm.createNotificationChannel(lms);
    }

    /** 새 영상강의 알림. 1개면 그 항목 수정 화면, 여러 개면 강의 탭으로 연결. */
    public static void showNewVideos(Context ctx, java.util.List<Task> videos) {
        showNew(ctx, videos, true);
    }

    /** 새 과제 알림. 1개면 그 항목 수정 화면, 여러 개면 과제 탭으로 연결. */
    public static void showNewTasks(Context ctx, java.util.List<Task> tasks) {
        showNew(ctx, tasks, false);
    }

    private static void showNew(Context ctx, java.util.List<Task> items, boolean video) {
        if (!allowed(ctx) || items.isEmpty()) return;
        createChannels(ctx);

        Task first = items.get(0);
        Intent open = items.size() == 1
                ? new Intent(ctx, TaskEditActivity.class).putExtra(TaskEditActivity.EXTRA_TASK_ID, first.id)
                : new Intent(ctx, MainActivity.class)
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

    /** 마감 N시간 전 알림. 누르면 그 과제 화면이 열린다. */
    public static void showDeadline(Context ctx, Task task, String whenLabel) {
        if (!allowed(ctx)) return;
        createChannels(ctx);

        Intent open = new Intent(ctx, TaskEditActivity.class)
                .putExtra(TaskEditActivity.EXTRA_TASK_ID, task.id);
        PendingIntent pi = PendingIntent.getActivity(ctx, (int) task.id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = "⏰ 마감 " + whenLabel + " 전";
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
}
