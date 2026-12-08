package com.knu.deadline;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 공주대 Canvas LMS(knulms.kongju.ac.kr) REST API 클라이언트. */
public class CanvasClient {
    public static final String BASE = "https://knulms.kongju.ac.kr";
    private static final Pattern NEXT_LINK = Pattern.compile("<([^>]+)>;\\s*rel=\"next\"");

    /** 앱 안 LMS 로그인(주차학습 토큰)이 만료되었을 때. */
    public static class LearningxExpiredException extends IOException {
        public LearningxExpiredException() { super("LMS 로그인이 만료되었습니다"); }
    }

    /** 토큰이 거부되었을 때(만료/폐기). */
    public static class AuthException extends IOException {
        public AuthException() { super("토큰이 유효하지 않습니다"); }
    }

    private final String token;

    /** 마지막 fetchVideoLectures 에서 주차학습으로 읽은 과목과, 그 과목의 모든 영상 id (기간 지난 것 포함). */
    public final java.util.Set<Long> learningxCourses = new java.util.HashSet<>();
    public final java.util.Set<String> learningxVideoIds = new java.util.HashSet<>();

    public CanvasClient(String token) {
        this.token = token.trim();
    }

    /** 토큰 확인용: 로그인한 사용자 이름을 반환. */
    public String fetchUserName() throws IOException {
        try {
            JSONObject me = new JSONObject(get(BASE + "/api/v1/users/self").body);
            return me.optString("name", "알 수 없음");
        } catch (org.json.JSONException e) {
            throw new IOException("응답을 해석할 수 없습니다", e);
        }
    }

    /** 어제부터 60일 뒤까지의 플래너 항목(과제·퀴즈·토론·일정)을 가져온다. */
    public List<DeadlineItem> fetchDeadlines() throws IOException {
        Instant now = Instant.now();
        String start = now.minus(1, ChronoUnit.DAYS).toString();
        String end = now.plus(60, ChronoUnit.DAYS).toString();
        String url = BASE + "/api/v1/planner/items?per_page=100"
                + "&start_date=" + URLEncoder.encode(start, "UTF-8")
                + "&end_date=" + URLEncoder.encode(end, "UTF-8");

        List<DeadlineItem> result = new ArrayList<>();
        int pages = 0;
        while (url != null && pages++ < 20) {
            Response r = get(url);
            try {
                JSONArray arr = new JSONArray(r.body);
                for (int i = 0; i < arr.length(); i++) {
                    DeadlineItem item = parse(arr.getJSONObject(i));
                    if (item != null) result.add(item);
                }
            } catch (org.json.JSONException e) {
                throw new IOException("응답을 해석할 수 없습니다", e);
            }
            url = r.nextLink;
        }
        return result;
    }

    // ───────────── 영상강의 ─────────────
    // 영상강의(LearningX 강의콘텐츠 등)는 플래너(/planner/items)에 나오지 않고
    // 각 과목의 '모듈' 안에 외부 도구(ExternalTool)·링크·파일 항목으로만 올라온다.
    // 그래서 수강 중인 과목의 모듈을 직접 훑어서 영상 항목을 찾는다.

    /** 영상으로 보이는 제목/주소 */
    private static final Pattern VIDEO_HINT = Pattern.compile(
            "영상|동영상|녹화|차시|강의\\s*콘텐츠|video|vod|lecture|movie|youtu|kollus|commons|mp4",
            Pattern.CASE_INSENSITIVE);
    /** 외부 도구지만 영상이 아닌 것 */
    private static final Pattern NOT_VIDEO = Pattern.compile(
            "과제|퀴즈|시험|토론|출석부|설문|자료실|게시판|공지|zoom|화상", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_FILE = Pattern.compile("\\.(mp4|m4v|mov|avi|wmv|mkv|webm)$",
            Pattern.CASE_INSENSITIVE);
    /** LMS에 시청 기한이 없을 때 임시로 잡는 기간 */
    private static final long DEFAULT_WATCH_DAYS = 7;

    /** 수강 중인 과목 하나. */
    public static class Course {
        public final long id;
        public final String name;

        Course(long id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    /** 수강 중(학생)인 과목 목록. */
    public List<Course> fetchCourses() throws IOException {
        List<Course> list = new ArrayList<>();
        JSONArray courses = getAll(BASE + "/api/v1/courses?per_page=100"
                + "&enrollment_state=active&enrollment_type=student");
        for (int c = 0; c < courses.length(); c++) {
            JSONObject course = courses.optJSONObject(c);
            if (course == null || course.optBoolean("access_restricted_by_date")) continue;
            String name = course.optString("name", "");
            if (!name.isEmpty()) list.add(new Course(course.optLong("id"), name));
        }
        return list;
    }

    /**
     * 수강 중인 과목의 모듈에서 영상강의를 찾는다.
     * 마감일은 항목의 due_at → lock_at(이후 잠김) 순으로 쓰고, 둘 다 없으면
     * 공개일(없으면 지금)로부터 7일 뒤로 임시 지정한다(estimatedDue = true).
     */
    public List<DeadlineItem> fetchVideoLectures(List<Course> courses) throws IOException {
        return fetchVideoLectures(courses, null);
    }

    /**
     * @param learningxToken 앱 안 LMS 로그인으로 받은 주차학습 토큰. 있으면 과목마다 '주차학습'의
     *                       학습 진행 상태(완료 여부)를 그대로 읽고, 없거나 실패하면 모듈을 훑는 방식으로 대신한다.
     */
    public List<DeadlineItem> fetchVideoLectures(List<Course> courses, String learningxToken)
            throws IOException {
        List<DeadlineItem> result = new ArrayList<>();
        long now = System.currentTimeMillis();
        long oldest = now - Format.DAY; // 어제 이전에 끝난 건 제외

        for (Course course : courses) {
            long courseId = course.id;
            String courseName = course.name;
            if (learningxToken != null) {
                try {
                    List<DeadlineItem> lx = fetchLearningxVideos(courseId, courseName, learningxToken, now);
                    learningxCourses.add(courseId);
                    for (DeadlineItem v : lx) {
                        learningxVideoIds.add(v.id);
                        if (v.dueAt >= oldest) result.add(v);
                    }
                    continue; // 주차학습에서 읽었으면 이 과목은 끝
                } catch (LearningxExpiredException e) {
                    throw e;
                } catch (IOException | org.json.JSONException e) {
                    // 주차학습이 없는 과목 등: 아래의 모듈 방식으로
                }
            }
            Map<Long, JSONObject> subs = null; // 과목별 내 제출 상태 (필요할 때만 한 번 요청)
            boolean subsTried = false;
            try {
                JSONArray modules = getAll(BASE + "/api/v1/courses/" + courseId + "/modules?per_page=50"
                        + "&include%5B%5D=items&include%5B%5D=content_details");
                for (int m = 0; m < modules.length(); m++) {
                    JSONObject module = modules.getJSONObject(m);
                    JSONArray items = module.optJSONArray("items");
                    if (items == null && module.optInt("items_count") > 0) {
                        // 항목이 많으면 Canvas가 items를 생략하므로 따로 요청
                        items = getAll(BASE + "/api/v1/courses/" + courseId + "/modules/"
                                + module.optLong("id") + "/items?per_page=100&include%5B%5D=content_details");
                    }
                    if (items == null) continue;
                    Long moduleUnlock = parseDate(module.optString("unlock_at", null));
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject it = items.getJSONObject(i);
                        // 출석(성적)과 연결된 영상은 '과제' 형태라서, 내 제출 상태로 시청 여부를 확인
                        if (!subsTried && isVideoAssignment(it)) {
                            subsTried = true;
                            try {
                                subs = fetchMySubmissions(courseId);
                            } catch (AuthException e) {
                                throw e;
                            } catch (IOException e) {
                                subs = null; // 이 과목의 출석 연동 영상은 이번엔 건너뜀
                            }
                        }
                        DeadlineItem v = parseVideo(it, courseId, courseName, moduleUnlock, now, subs);
                        if (v != null && v.dueAt >= oldest) result.add(v);
                    }
                }
            } catch (AuthException e) {
                throw e;
            } catch (IOException | org.json.JSONException e) {
                // 모듈 탭을 숨긴 과목 등(403/404)은 건너뛰고 다른 과목 계속
            }
        }
        return result;
    }

    /**
     * 과목의 '주차학습'(LearningX) 목록에서 영상만 골라, LMS에 표시되는 학습 진행 상태로 완료 여부를 정한다.
     * 응답 예: module_items[].content_data.item_content_data.content_type = "mp4",
     *         completed = true, attendance_status = "attendance", content_data.due_at = 출석 인정 마감
     */
    private List<DeadlineItem> fetchLearningxVideos(long courseId, String courseName, String lxToken,
                                                    long now) throws IOException, org.json.JSONException {
        Response r = get(BASE + "/learningx/api/v1/courses/" + courseId + "/modules?include_detail=true",
                "Bearer " + lxToken, true);
        JSONArray modules = new JSONArray(r.body);
        List<DeadlineItem> list = new ArrayList<>();
        for (int m = 0; m < modules.length(); m++) {
            JSONObject module = modules.getJSONObject(m);
            JSONArray items = module.optJSONArray("module_items");
            if (items == null) continue;
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.getJSONObject(i);
                JSONObject cd = it.optJSONObject("content_data");
                if (cd == null || !cd.optBoolean("published", true)) continue;
                JSONObject content = cd.optJSONObject("item_content_data");
                String ctype = content == null ? "" : content.optString("content_type", "");
                boolean video = "mp4".equals(ctype) || "movie".equals(ctype) || "video".equals(ctype)
                        || "youtube".equals(ctype) || (content != null && content.optBoolean("progress_support"));
                if (!video) continue; // pdf·파일 등 제외

                Long due = parseDate(cd.optString("due_at", null));
                Long unlock = parseDate(cd.optString("unlock_at", null));
                boolean estimated = due == null;
                if (estimated) {
                    due = parseDate(cd.optString("lock_at", null));
                    estimated = due == null;
                }
                if (estimated) {
                    long base = unlock != null ? unlock : now;
                    due = Format.startOfDay(base + Format.DAY * DEFAULT_WATCH_DAYS) + Format.DAY - 60_000L;
                }
                // 학습 진행 상태: completed=true 또는 출석·지각 처리되면 본 강의
                String att = it.optString("attendance_status", "");
                boolean done = it.optBoolean("completed")
                        || "attendance".equals(att) || "late".equals(att);

                String title = it.optString("title", cd.optString("title", "(제목 없음)"));
                String url = BASE + "/courses/" + courseId + "/modules/items/" + it.optLong("module_item_id");
                // Canvas 모듈 항목 번호와 같으므로, 예전 방식으로 들어온 영상과 같은 항목으로 합쳐짐
                String id = DeadlineItem.TYPE_VIDEO + "_" + courseId + "_" + it.optLong("module_item_id");
                list.add(new DeadlineItem(id, DeadlineItem.TYPE_VIDEO, title, courseName, due, url, done, estimated));
            }
        }
        return list;
    }

    /** 모듈 안의 '과제' 항목 중 제목이 영상처럼 보이는 것 (LearningX 출석 연동 영상 등). */
    private static boolean isVideoAssignment(JSONObject it) {
        return "Assignment".equals(it.optString("type"))
                && VIDEO_HINT.matcher(it.optString("title", "")).find()
                && !NOT_VIDEO.matcher(it.optString("title", "")).find();
    }

    /** 이 과목에서 내 제출 기록: 과제 id → 제출 정보. */
    private Map<Long, JSONObject> fetchMySubmissions(long courseId) throws IOException {
        Map<Long, JSONObject> map = new HashMap<>();
        JSONArray arr = getAll(BASE + "/api/v1/courses/" + courseId
                + "/students/submissions?student_ids%5B%5D=self&per_page=100");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject s = arr.optJSONObject(i);
            if (s != null) map.put(s.optLong("assignment_id"), s);
        }
        return map;
    }

    /** 제출(또는 시청 후 출석 점수 반영)이 확인되면 true. */
    static boolean isSubmitted(JSONObject s) {
        if (s == null) return false;
        if (s.optBoolean("excused")) return true;
        if (notEmpty(s.optString("submitted_at", ""))) return true;
        String state = s.optString("workflow_state", "");
        if ("submitted".equals(state) || "pending_review".equals(state)) return true;
        if ("graded".equals(state)) {
            // 출석(시청) 점수는 '완료/미완료'(pass/fail)로 매겨져 점수가 0이거나 비어 있을 수 있음
            if (s.optDouble("score", 0) > 0) return true;
            String grade = s.optString("grade", "").trim().toLowerCase();
            if (!notEmpty(grade)) grade = s.optString("entered_grade", "").trim().toLowerCase();
            return notEmpty(grade) && !grade.equals("incomplete") && !grade.equals("fail")
                    && !grade.equals("0") && !grade.equals("0.0") && !grade.equals("결석");
        }
        return false;
    }

    private static boolean notEmpty(String v) {
        return v != null && !v.isEmpty() && !"null".equals(v);
    }

    private static DeadlineItem parseVideo(JSONObject it, long courseId, String courseName,
                                           Long moduleUnlock, long now, Map<Long, JSONObject> subs) {
        if (it.has("published") && !it.optBoolean("published", true)) return null;
        String type = it.optString("type");
        String title = it.optString("title", "");
        String link = it.optString("external_url", "") + " " + it.optString("url", "");

        boolean video;
        switch (type) {
            case "ExternalTool": // LearningX 강의콘텐츠는 대부분 이 형태
                video = !NOT_VIDEO.matcher(title).find();
                break;
            case "ExternalUrl":
                video = VIDEO_HINT.matcher(title + " " + link).find();
                break;
            case "File":
                video = VIDEO_FILE.matcher(title).find() || VIDEO_HINT.matcher(title).find();
                break;
            case "Page":
                video = VIDEO_HINT.matcher(title).find();
                break;
            case "Assignment": // 출석과 연결된 영상 (제목으로 판단, 제출 기록을 못 받으면 건너뜀)
                video = isVideoAssignment(it) && subs != null;
                break;
            default: // Quiz/Discussion 은 플래너에서 과제로 가져옴
                video = false;
        }
        if (!video) return null;

        JSONObject cd = it.optJSONObject("content_details");
        Long due = null, unlock = moduleUnlock;
        if (cd != null) {
            due = parseDate(cd.optString("due_at", null));
            if (due == null) due = parseDate(cd.optString("lock_at", null));
            Long u = parseDate(cd.optString("unlock_at", null));
            if (u != null) unlock = u;
        }
        boolean estimated = due == null;
        if (estimated) {
            long base = unlock != null ? unlock : now;
            due = base + Format.DAY * DEFAULT_WATCH_DAYS;
            // 마감 시각을 그날 23:59로
            due = Format.startOfDay(due) + Format.DAY - 60_000L;
        }

        // 시청 여부: ① 모듈 완료 조건(must_view 등)을 채웠는지 ② 출석 연동 영상이면 제출/출석 점수가 있는지
        JSONObject req = it.optJSONObject("completion_requirement");
        boolean done = req != null && req.optBoolean("completed");

        String url = it.optString("html_url", "");
        if (url.startsWith("/")) url = BASE + url;
        String id = DeadlineItem.TYPE_VIDEO + "_" + courseId + "_" + it.optLong("id");
        if ("Assignment".equals(type)) {
            long assignmentId = it.optLong("content_id");
            if (subs != null && isSubmitted(subs.get(assignmentId))) done = true;
            // 플래너에도 같은 과제가 'assignment_<id>'로 나오므로 같은 id를 써서 한 항목으로 합침
            id = "assignment_" + assignmentId;
        }
        return new DeadlineItem(id, DeadlineItem.TYPE_VIDEO, title, courseName, due, url, done, estimated);
    }

    private static Long parseDate(String s) {
        if (s == null || s.isEmpty() || "null".equals(s)) return null;
        try {
            return OffsetDateTime.parse(s).toInstant().toEpochMilli();
        } catch (Exception e) {
            return null;
        }
    }

    /** 페이지를 따라가며 JSON 배열을 모두 합친다. */
    private JSONArray getAll(String url) throws IOException {
        JSONArray all = new JSONArray();
        int pages = 0;
        while (url != null && pages++ < 20) {
            Response r = get(url);
            try {
                JSONArray arr = new JSONArray(r.body);
                for (int i = 0; i < arr.length(); i++) all.put(arr.get(i));
            } catch (org.json.JSONException e) {
                throw new IOException("응답을 해석할 수 없습니다", e);
            }
            url = r.nextLink;
        }
        return all;
    }

    private static DeadlineItem parse(JSONObject o) {
        String type = o.optString("plannable_type");
        if ("announcement".equals(type)) return null;
        JSONObject p = o.optJSONObject("plannable");
        if (p == null) return null;

        String date = firstNonEmpty(p.optString("due_at", null), o.optString("plannable_date", null),
                p.optString("todo_date", null));
        if (date == null) return null;
        long dueAt;
        try {
            dueAt = OffsetDateTime.parse(date).toInstant().toEpochMilli();
        } catch (Exception e) {
            return null;
        }

        boolean done = false;
        JSONObject sub = o.optJSONObject("submissions"); // false 이거나 객체
        if (sub != null && (sub.optBoolean("submitted") || sub.optBoolean("excused"))) done = true;
        JSONObject override = o.optJSONObject("planner_override");
        if (override != null && override.optBoolean("marked_complete")) done = true;

        String url = o.optString("html_url", "");
        if (url.startsWith("/")) url = BASE + url;
        String course = o.optString("context_name", "");
        String title = p.optString("title", p.optString("name", "(제목 없음)"));
        String id = type + "_" + o.optString("plannable_id", p.optString("id"));
        return new DeadlineItem(id, type, title, course, dueAt, url, done);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) if (v != null && !v.isEmpty() && !"null".equals(v)) return v;
        return null;
    }

    private static class Response {
        String body;
        String nextLink;
    }

    private Response get(String url) throws IOException {
        return get(url, "Bearer " + token, false);
    }

    private Response get(String url, String authorization, boolean learningx) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Authorization", authorization);
        c.setRequestProperty("Accept", "application/json");
        try {
            int code = c.getResponseCode();
            if (code == 401) throw learningx ? new LearningxExpiredException() : new AuthException();
            if (code / 100 != 2) throw new IOException("서버 오류 (HTTP " + code + ")");
            Response r = new Response();
            r.body = readAll(c.getInputStream());
            if (r.body.startsWith("while(1);")) r.body = r.body.substring(9);
            String link = c.getHeaderField("Link");
            if (link != null) {
                Matcher m = NEXT_LINK.matcher(link);
                if (m.find()) r.nextLink = m.group(1);
            }
            return r;
        } finally {
            c.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
