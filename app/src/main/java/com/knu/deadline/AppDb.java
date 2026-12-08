package com.knu.deadline;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 과제를 기기 내부 SQLite에 저장한다. */
public class AppDb extends SQLiteOpenHelper {
    private static final String NAME = "assignments.db";
    private static final int VERSION = 3;

    private static AppDb instance;

    public static synchronized AppDb get(Context ctx) {
        if (instance == null) instance = new AppDb(ctx.getApplicationContext());
        return instance;
    }

    private AppDb(Context ctx) {
        super(ctx, NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "external_id TEXT UNIQUE,"
                + "kind TEXT NOT NULL DEFAULT 'task',"
                + "title TEXT NOT NULL,"
                + "subject TEXT NOT NULL DEFAULT '',"
                + "description TEXT NOT NULL DEFAULT '',"
                + "url TEXT NOT NULL DEFAULT '',"
                + "due_at INTEGER NOT NULL,"
                + "importance INTEGER NOT NULL DEFAULT 2,"
                + "estimated_minutes INTEGER NOT NULL DEFAULT 0,"
                + "completed INTEGER NOT NULL DEFAULT 0,"
                + "completed_at INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) { // 과제/영상강의 구분 추가
            db.execSQL("ALTER TABLE tasks ADD COLUMN kind TEXT NOT NULL DEFAULT 'task'");
            db.execSQL("UPDATE tasks SET kind = 'video' WHERE external_id LIKE 'video\\_%' ESCAPE '\\'");
        }
        if (oldVersion < 3) { // 영상강의 부제목 '🎬 영상강의 (LMS에서 가져옴)…' 지우기
            db.execSQL("UPDATE tasks SET description = '' WHERE kind = 'video' "
                    + "AND description LIKE '%영상강의 (LMS에서 가져옴)%'");
        }
    }

    // ───────────── 과제 ─────────────

    /** 전체 과제 (마감일 순). */
    public List<Task> getTasks() {
        return queryTasks(null, null);
    }

    public Task getTask(long id) {
        List<Task> l = queryTasks("id = ?", new String[]{String.valueOf(id)});
        return l.isEmpty() ? null : l.get(0);
    }

    public Task findByExternalId(String externalId) {
        List<Task> l = queryTasks("external_id = ?", new String[]{externalId});
        return l.isEmpty() ? null : l.get(0);
    }

    private List<Task> queryTasks(String where, String[] args) {
        List<Task> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("tasks", null, where, args,
                null, null, "due_at ASC")) {
            while (c.moveToNext()) {
                Task t = new Task();
                t.id = c.getLong(c.getColumnIndexOrThrow("id"));
                int ext = c.getColumnIndexOrThrow("external_id");
                t.externalId = c.isNull(ext) ? null : c.getString(ext);
                t.kind = c.getString(c.getColumnIndexOrThrow("kind"));
                t.title = c.getString(c.getColumnIndexOrThrow("title"));
                t.subject = c.getString(c.getColumnIndexOrThrow("subject"));
                t.description = c.getString(c.getColumnIndexOrThrow("description"));
                t.url = c.getString(c.getColumnIndexOrThrow("url"));
                t.dueAt = c.getLong(c.getColumnIndexOrThrow("due_at"));
                t.importance = c.getInt(c.getColumnIndexOrThrow("importance"));
                t.estimatedMinutes = c.getInt(c.getColumnIndexOrThrow("estimated_minutes"));
                t.completed = c.getInt(c.getColumnIndexOrThrow("completed")) != 0;
                t.completedAt = c.getLong(c.getColumnIndexOrThrow("completed_at"));
                t.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
                list.add(t);
            }
        }
        return list;
    }

    private static ContentValues values(Task t) {
        ContentValues v = new ContentValues();
        if (t.externalId != null) v.put("external_id", t.externalId);
        v.put("kind", t.kind == null ? Task.KIND_TASK : t.kind);
        v.put("title", t.title);
        v.put("subject", t.subject == null ? "" : t.subject);
        v.put("description", t.description == null ? "" : t.description);
        v.put("url", t.url == null ? "" : t.url);
        v.put("due_at", t.dueAt);
        v.put("importance", t.importance);
        v.put("estimated_minutes", t.estimatedMinutes);
        v.put("completed", t.completed ? 1 : 0);
        v.put("completed_at", t.completedAt);
        v.put("created_at", t.createdAt);
        return v;
    }

    /** 새 과제를 저장하고 id를 채워 돌려준다. */
    public long insertTask(Task t) {
        if (t.createdAt == 0) t.createdAt = System.currentTimeMillis();
        t.id = getWritableDatabase().insert("tasks", null, values(t));
        return t.id;
    }

    public void updateTask(Task t) {
        getWritableDatabase().update("tasks", values(t), "id = ?",
                new String[]{String.valueOf(t.id)});
    }

    public void setCompleted(long id, boolean completed) {
        ContentValues v = new ContentValues();
        v.put("completed", completed ? 1 : 0);
        v.put("completed_at", completed ? System.currentTimeMillis() : 0);
        getWritableDatabase().update("tasks", v, "id = ?", new String[]{String.valueOf(id)});
    }

    public void deleteTask(long id) {
        getWritableDatabase().delete("tasks", "id = ?", new String[]{String.valueOf(id)});
    }

    /** 과제에 쓰인 과목 이름들 (가나다순, 중복 없음). */
    public List<String> getSubjects() {
        List<String> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT DISTINCT subject FROM tasks WHERE subject <> '' ORDER BY subject", null)) {
            while (c.moveToNext()) list.add(c.getString(0));
        }
        return list;
    }
}
