package com.knu.deadline;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** (선택 기능) Canvas LMS의 마감 항목을 받아 과제 목록에 합친다. */
public class SyncWorker extends Worker {
    public SyncWorker(@NonNull Context ctx, @NonNull WorkerParameters params) {
        super(ctx, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            sync(getApplicationContext());
            return Result.success();
        } catch (CanvasClient.AuthException e) {
            return Result.failure(); // 토큰 문제: 재시도해도 소용없음
        } catch (IOException e) {
            return Result.retry();
        }
    }

    /**
     * 가져온 항목을 과제로 저장한다. 이미 있는 항목은 제목·마감일·링크만 갱신하고,
     * 사용자가 바꾼 과목·설명·중요도와 직접 완료 처리한 상태는 유지한다.
     * 영상강의는 모듈에서 따로 찾아 같이 넣고, 새로 올라온 영상이 있으면 알림을 띄운다.
     * @return 새로 추가된 과제 수
     */
    public static int sync(Context ctx) throws IOException {
        String token = Store.getToken(ctx);
        if (token == null) throw new CanvasClient.AuthException();
        try {
            CanvasClient client = new CanvasClient(token);
            List<DeadlineItem> items = new ArrayList<>(client.fetchDeadlines());

            boolean videosOk = true;
            try {
                List<CanvasClient.Course> courses = client.fetchCourses();
                List<String> names = new ArrayList<>();
                for (CanvasClient.Course c : courses) names.add(c.name);
                Courses.saveKnown(ctx, names);
                try {
                    items.addAll(client.fetchVideoLectures(courses, Store.getLearningxToken(ctx)));
                } catch (CanvasClient.LearningxExpiredException e) {
                    Store.setLearningxExpired(ctx); // 다시 로그인할 때까지는 예전 방식으로
                    items.addAll(client.fetchVideoLectures(courses, null));
                }
            } catch (CanvasClient.AuthException e) {
                throw e;
            } catch (IOException e) {
                videosOk = false; // 영상만 실패해도 과제는 저장
            }

            AppDb db = AppDb.get(ctx);
            int added = 0;
            List<Task> newVideos = new ArrayList<>();
            java.util.Set<String> insertedNow = new java.util.HashSet<>();
            for (DeadlineItem item : items) {
                Task t = db.findByExternalId(item.id);
                if (t == null) {
                    t = new Task();
                    t.externalId = item.id;
                    t.kind = DeadlineItem.TYPE_VIDEO.equals(item.type) ? Task.KIND_VIDEO : Task.KIND_TASK;
                    t.title = item.title;
                    t.subject = item.course;
                    t.description = describe(item);
                    t.url = item.url;
                    t.dueAt = item.dueAt;
                    t.completed = item.completed;
                    if (t.completed) t.completedAt = System.currentTimeMillis();
                    db.insertTask(t);
                    insertedNow.add(item.id);
                    added++;
                    // 알림을 끈 과목·분류(예: 비교과목)는 새 영상 알림에서 제외
                    if (t.isVideo() && !t.completed && Courses.alarmsOn(ctx, t.subject)) newVideos.add(t);
                } else {
                    t.title = item.title;
                    // 출석 연동 영상은 플래너(과제)와 모듈(영상) 양쪽에서 오므로 영상 쪽 정보로 맞춤
                    boolean becameVideo = DeadlineItem.TYPE_VIDEO.equals(item.type) && !t.isVideo();
                    if (becameVideo) {
                        t.kind = Task.KIND_VIDEO;
                        if (t.description.endsWith("(LMS에서 가져옴)")) t.description = describe(item);
                    }
                    // 임시 마감일은 처음 한 번만 넣고, 이후에는 사용자가 고친 값을 유지
                    if (!item.estimatedDue) t.dueAt = item.dueAt;
                    t.url = item.url;
                    if (item.completed && !t.completed) {
                        t.completed = true;
                        t.completedAt = System.currentTimeMillis();
                    }
                    db.updateTask(t);
                    if (becameVideo && insertedNow.contains(item.id) && !t.completed
                            && Courses.alarmsOn(ctx, t.subject)) {
                        newVideos.add(t);
                    }
                }
            }

            // 처음 영상 동기화 때는 이미 올라와 있던 영상을 '새 영상'으로 알리지 않음
            if (videosOk) {
                if (Store.videoBaselineDone(ctx) && !newVideos.isEmpty()) {
                    Notifications.showNewVideos(ctx, newVideos);
                }
                Store.setVideoBaselineDone(ctx);
            }

            // 주차학습으로 읽은 과목은, 예전 방식으로 잘못 들어온 영상 아닌 항목(PDF·파일 등)을 정리
            if (!client.learningxCourses.isEmpty()) {
                for (Task old : db.getTasks()) {
                    if (old.externalId == null || !old.externalId.startsWith(DeadlineItem.TYPE_VIDEO + "_")) continue;
                    String[] p = old.externalId.split("_");
                    if (p.length < 3) continue;
                    long courseId;
                    try { courseId = Long.parseLong(p[1]); } catch (NumberFormatException e) { continue; }
                    if (client.learningxCourses.contains(courseId)
                            && !client.learningxVideoIds.contains(old.externalId)) {
                        db.deleteTask(old.id);
                    }
                }
            }

            Store.setSynced(ctx);
            ReminderScheduler.reschedule(ctx);
            return added;
        } catch (IOException e) {
            Store.setError(ctx, e.getMessage());
            throw e;
        }
    }

    private static String describe(DeadlineItem item) {
        if (!DeadlineItem.TYPE_VIDEO.equals(item.type)) {
            return item.typeLabel() + " (LMS에서 가져옴)";
        }
        String d = "🎬 영상강의 (LMS에서 가져옴)";
        if (item.estimatedDue) {
            d += "\n※ LMS에 시청 마감일이 없어 공개일로부터 7일 뒤로 임시 설정했어요. "
                    + "실제 출석 인정 기간에 맞게 [수정]에서 바꿔 주세요.";
        }
        return d;
    }
}
