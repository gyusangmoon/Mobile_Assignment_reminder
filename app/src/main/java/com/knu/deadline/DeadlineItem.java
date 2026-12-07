package com.knu.deadline;

import org.json.JSONException;
import org.json.JSONObject;

/** 마감이 있는 항목 하나 (과제, 퀴즈, 토론, 일정 등). */
public class DeadlineItem {
    /** 강의 모듈에서 찾은 영상강의 (Canvas plannable_type 이 아닌 앱 자체 구분값). */
    public static final String TYPE_VIDEO = "video";

    public final String id;        // 예: assignment_1234
    public final String type;      // Canvas plannable_type
    public final String title;
    public final String course;
    public final long dueAt;       // epoch millis
    public final String url;
    public final boolean completed;
    /** true 면 LMS에 마감일이 없어 앱이 임시로 정한 마감일 (영상강의 등). */
    public final boolean estimatedDue;

    public DeadlineItem(String id, String type, String title, String course,
                        long dueAt, String url, boolean completed) {
        this(id, type, title, course, dueAt, url, completed, false);
    }

    public DeadlineItem(String id, String type, String title, String course,
                        long dueAt, String url, boolean completed, boolean estimatedDue) {
        this.estimatedDue = estimatedDue;
        this.id = id;
        this.type = type;
        this.title = title;
        this.course = course;
        this.dueAt = dueAt;
        this.url = url;
        this.completed = completed;
    }

    public String typeLabel() {
        switch (type) {
            case "assignment": return "과제";
            case "quiz": return "퀴즈";
            case "discussion_topic": return "토론";
            case "calendar_event": return "일정";
            case "wiki_page": return "페이지";
            case "planner_note": return "메모";
            case TYPE_VIDEO: return "영상강의";
            default: return "항목";
        }
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("type", type);
        o.put("title", title);
        o.put("course", course);
        o.put("dueAt", dueAt);
        o.put("url", url);
        o.put("completed", completed);
        return o;
    }

    public static DeadlineItem fromJson(JSONObject o) {
        return new DeadlineItem(o.optString("id"), o.optString("type"), o.optString("title"),
                o.optString("course"), o.optLong("dueAt"), o.optString("url"),
                o.optBoolean("completed"));
    }
}
