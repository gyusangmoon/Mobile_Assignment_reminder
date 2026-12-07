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
    public static final String CHANNEL_TIMER = "timer";
    public static final String CHANNEL_LMS = "lms_new";
    private static final int TIMER_NOTIFICATION_ID = 1;

    private Notifications() {}

    public static void createChannels(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        NotificationChannel deadline = new NotificationChannel(CHANNEL_DEADLINE,
                ctx.getString(R.string.channel_deadline), NotificationManager.IMPORTANCE_HIGH);
        deadline.setDescription("과제 마감이 다가오면 알려 줍니다");
        nm.createNotificationChannel(deadline);

        NotificationChannel timer = new NotificationChannel(CHANNEL_TIMER,
                ctx.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_HIGH);
        timer.setDescription("집중·휴식 타이머가 끝나면 알려 줍니다");
        nm.createNotificationChannel(timer);

        NotificationChannel lms = new NotificationChannel(CHANNEL_LMS,
                ctx.getString(R.string.channel_lms), NotificationManager.IMPORTANCE_HIGH);
        lms.setDescription("LMS에 새 영상강의가 올라오면 알려 줍니다");
        nm.createNotificationChannel(lms);
    }

    /** 새 영상강의 알림. 1개면 그 과제 상세, 여러 개면 과제 목록으로 연결. */
    public static void showNewVideos(Context ctx, java.util.List<Task> videos) {
        if (!allowed(ctx) || videos.isEmpty()) return;
        createChannels(ctx);

        Task first = videos.get(0);
        Intent open = videos.size() == 1
                ? new Intent(ctx, TaskDetailActivity.class).putExtra(TaskDetailActivity.EXTRA_TASK_ID, first.id)
                : new Intent(ctx, MainActivity.class).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_LECTURES)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 3, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = videos.size() == 1 ? "🎬 새 영상강의가 올라왔어요" : "🎬 새 영상강의 " + videos.size() + "개";
        StringBuilder big = new StringBuilder();
        for (Task v : videos) {
            if (big.length() > 0) big.append('\n');
            big.append("• ").append(v.subject.isEmpty() ? "" : "[" + v.subject + "] ").append(v.title)
                    .append(" (~").append(Format.dateTime(v.dueAt)).append(")");
        }
        String text = (first.subject.isEmpty() ? "" : "[" + first.subject + "] ") + first.title
                + (videos.size() > 1 ? " 외 " + (videos.size() - 1) + "개" : "");

        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_LMS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi)
                .setAutoCancel(true);
        NotificationManagerCompat.from(ctx).notify(3, b.build());
    }

    private static boolean allowed(Context ctx) {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** 마감 N시간 전 알림. 누르면 과제 상세 화면이 열린다. */
    public static void showDeadline(Context ctx, Task task, String whenLabel) {
        if (!allowed(ctx)) return;
        createChannels(ctx);

        Intent open = new Intent(ctx, TaskDetailActivity.class)
                .putExtra(TaskDetailActivity.EXTRA_TASK_ID, task.id);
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

    /** 집중/휴식 타이머 종료 알림. 누르면 타이머 화면이 열린다. */
    public static void showTimerDone(Context ctx, boolean focusDone, int breakMinutes) {
        if (!allowed(ctx)) return;
        createChannels(ctx);

        Intent open = new Intent(ctx, MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_TIMER)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 2, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = focusDone ? "집중 완료! 🎉" : "휴식 끝!";
        String text = focusDone ? "수고했어요. " + breakMinutes + "분 동안 쉬어 볼까요?"
                : "다시 집중을 시작해 볼까요?";

        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_TIMER)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pi)
                .setAutoCancel(true);
        NotificationManagerCompat.from(ctx).notify(TIMER_NOTIFICATION_ID, b.build());
    }
}
