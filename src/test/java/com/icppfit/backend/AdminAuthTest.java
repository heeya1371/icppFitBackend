package com.icppfit.backend;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.icppfit.backend.program.*;
import com.icppfit.backend.user.*;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 관리자 API는 ADMIN만 쓸 수 있다. 메모리 DB(H2)에서 실행한다. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.ai.google.genai.api-key=test"})
@AutoConfigureMockMvc
class AdminAuthTest {

    private static final String SAVE = "/api/admin/programs", EXTRACT = "/api/admin/programs/extract";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired AuthService auth;
    @Autowired ProgramRepository programs;

    private String tokenFor(String loginId, Role role) {
        User user = new User(loginId, auth.hashPassword("test-pass-1"), role);
        user.updateProfile("테스트", "컴퓨터공학과", 1, 5);
        users.save(user);
        return auth.login(loginId, "test-pass-1");
    }

    private ResultActions send(String path, String token, MediaType type, String body) throws Exception {
        var req = post(path).contentType(type).content(body);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return mvc.perform(req);
    }

    private ResultActions put(String path, String token, String body) throws Exception {
        return mvc.perform(request(org.springframework.http.HttpMethod.PUT, path).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions remove(String path, String token) throws Exception {
        return mvc.perform(delete(path).header("Authorization", "Bearer " + token));
    }

    @Test
    void editAndDelete() throws Exception {
        String student = tokenFor("student2", Role.STUDENT), admin = tokenFor("admin2", Role.ADMIN);
        String body = "{\"draft\":{\"title\":\"%s\",\"score\":%d,\"scheduleType\":\"FIXED\",\"sessions\":[{\"startAt\":\"2030-01-0%dT10:00\",\"endAt\":\"2030-01-02T12:00\"}],\"targets\":[{\"grade\":1}]},\"sourceText\":null}";
        int id = JsonPath.read(send(SAVE, admin, MediaType.APPLICATION_JSON, body.formatted("수정 전", 5, 2))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String path = SAVE + "/" + id, detail = "/api/programs/" + id;

        put(path, student, body.formatted("학생이 수정", 1, 2)).andExpect(status().isForbidden());
        remove(path, student).andExpect(status().isForbidden());
        put(path, admin, body.formatted("AI 코딩 입문 특강", 5, 2)).andExpect(status().isConflict());
        put(path, admin, body.formatted("시간이 틀림", 9, 3)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_TIME"));
        put(path, admin, body.formatted("수정 후", 20, 1)).andExpect(status().isOk());
        mvc.perform(get(detail).header("Authorization", "Bearer " + student))
                .andExpect(jsonPath("$.program.title").value("수정 후")).andExpect(jsonPath("$.program.score").value(20))
                .andExpect(jsonPath("$.program.sessions", hasSize(1)))
                .andExpect(jsonPath("$.program.sessions[0].startAt").value("2030-01-01T10:00:00"))
                .andExpect(jsonPath("$.program.targets", hasSize(1)));

        send("/api/participations", student, MediaType.APPLICATION_JSON, "{\"programId\":" + id + "}").andExpect(status().isCreated());
        remove(path, admin).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IN_USE"));
        long other = programs.findAll().stream().filter(p -> p.getId() != id).findFirst().orElseThrow().getId();
        remove(SAVE + "/" + other, admin).andExpect(status().isNoContent());
        remove(SAVE + "/" + other, admin).andExpect(status().isNotFound());
        put(SAVE + "/" + other, admin, body.formatted("없는 것", 1, 2)).andExpect(status().isNotFound());
    }

    /** 점수는 새로 등록하거나 바꿀 때만 5~20점이어야 한다. 예전 점수를 그대로 두면 다른 항목은 고칠 수 있다. */
    @Test
    void scoreRange() throws Exception {
        String admin = tokenFor("admin3", Role.ADMIN);
        String body = "{\"draft\":{\"title\":\"%s\",\"score\":%s,\"scheduleType\":\"ALWAYS\"},\"sourceText\":null}";
        for (String bad : new String[]{"4", "21", "-1"}) {
            send(SAVE, admin, MediaType.APPLICATION_JSON, body.formatted("점수 " + bad, bad)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("BAD_SCORE"));
        }
        send(SAVE, admin, MediaType.APPLICATION_JSON, body.formatted("점수 미정", "null")).andExpect(status().isCreated());

        long old = programs.save(new Program("예전 점수", null, null, 2, null, ScheduleType.ALWAYS, "", "")).getId();
        put(SAVE + "/" + old, admin, body.formatted("제목만 수정", 2)).andExpect(status().isOk());
        put(SAVE + "/" + old, admin, body.formatted("점수도 수정", 3)).andExpect(status().isBadRequest());
        put(SAVE + "/" + old, admin, body.formatted("점수도 수정", 5)).andExpect(status().isOk());
    }

    @Test
    void studentActivity() throws Exception {
        String student = tokenFor("student4", Role.STUDENT), admin = tokenFor("admin4", Role.ADMIN);
        long program = programs.save(new Program("활동 조회", null, null, 5, null, ScheduleType.ALWAYS, "", "")).getId();
        String list = SAVE + "/" + program + "/participations";
        int id = JsonPath.read(send("/api/participations", student, MediaType.APPLICATION_JSON, "{\"programId\":" + program + "}")
                .andExpect(jsonPath("$.example").value(false)).andReturn().getResponse().getContentAsString(), "$.id");
        String one = "/api/admin/participations/" + id, done = "{\"status\":\"COMPLETED\"}";

        mvc.perform(get(list)).andExpect(status().isUnauthorized());
        mvc.perform(get(list).header("Authorization", "Bearer " + student)).andExpect(status().isForbidden());
        patchJson(one, student, done).andExpect(status().isForbidden());

        mvc.perform(get(list).header("Authorization", "Bearer " + admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].loginId").value("student4"))
                .andExpect(jsonPath("$[0].status").value("PLANNED")).andExpect(jsonPath("$[0].passwordHash").doesNotExist());
        patchJson(one, admin, done).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(get("/api/participations").header("Authorization", "Bearer " + student))
                .andExpect(jsonPath("$.completedScore").value(5));
        patchJson(one, admin, "{}").andExpect(status().isBadRequest());
        patchJson("/api/admin/participations/999999", admin, done).andExpect(status().isNotFound());
        mvc.perform(get(SAVE + "/999999/participations").header("Authorization", "Bearer " + admin)).andExpect(status().isNotFound());
    }

    @Test
    void dummyIsMarkedAsExample() throws Exception {
        programs.save(new Program("실제 공지", null, null, 5, null, ScheduleType.ALWAYS, "", "원문"));
        mvc.perform(get("/api/programs"))
                .andExpect(jsonPath("$[?(@.title=='온라인 진로 설문 및 검사')].example").value(true))
                .andExpect(jsonPath("$[?(@.title=='실제 공지')].example").value(false));
    }

    private ResultActions patchJson(String path, String token, String body) throws Exception {
        return mvc.perform(request(HttpMethod.PATCH, path).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void onlyAdminCanUseAdminApi() throws Exception {
        String student = tokenFor("student", Role.STUDENT), admin = tokenFor("admin", Role.ADMIN);
        String draft = "{\"draft\":{\"title\":\"관리자 등록 테스트\"},\"sourceText\":\"\"}";

        for (String token : new String[]{null, "wrong"}) {
            send(SAVE, token, MediaType.APPLICATION_JSON, draft).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
            send(EXTRACT, token, MediaType.TEXT_PLAIN, " ").andExpect(status().isUnauthorized());
        }
        send(SAVE, student, MediaType.APPLICATION_JSON, draft).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        send(EXTRACT, student, MediaType.TEXT_PLAIN, " ").andExpect(status().isForbidden());

        send(SAVE, admin, MediaType.APPLICATION_JSON, draft).andExpect(status().isCreated());
        // 빈 공지는 AI를 부르기 전에 400으로 끝난다. 권한 검사를 통과했다는 뜻이다.
        send(EXTRACT, admin, MediaType.TEXT_PLAIN, " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_NOTICE"));
    }
}
