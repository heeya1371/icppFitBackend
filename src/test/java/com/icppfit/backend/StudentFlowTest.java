package com.icppfit.backend;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.icppfit.backend.program.*;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 개발용 MySQL을 건드리지 않도록 메모리 DB(H2)에서 실행한다. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flow;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.ai.google.genai.api-key=test"})
@AutoConfigureMockMvc
class StudentFlowTest {

    @Autowired MockMvc mvc;
    @Autowired ProgramRepository programs;

    private ResultActions send(HttpMethod method, String path, String token, String json) throws Exception {
        var req = request(method, path);
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (json != null) req.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(req);
    }

    private String signupAndLogin(String id) throws Exception {
        String body = """
                {"loginId":"%s","password":"test-pass-1","nickname":"테스트","department":"컴퓨터공학과","grade":1,"targetScore":5}""".formatted(id);
        send(HttpMethod.POST, "/api/auth/signup", null, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STUDENT")).andExpect(content().string(not(containsString("asswordHash"))));
        send(HttpMethod.POST, "/api/auth/signup", null, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
        String res = send(HttpMethod.POST, "/api/auth/login", null,
                "{\"loginId\":\"%s\",\"password\":\"test-pass-1\"}".formatted(id))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(res, "$.token");
    }

    private static int id(ResultActions r) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void wholeFlow() throws Exception {
        LocalDate day = LocalDate.now().plusDays(10);
        Program a = programs.save(new Program("A", null, null, 2, null, ScheduleType.FIXED, "", "")
                .session(day.atTime(14, 0), day.atTime(16, 0)).target(null, null));
        Program b = programs.save(new Program("B", null, null, 3, null, ScheduleType.FIXED, "", "")
                .session(day.atTime(15, 0), day.atTime(17, 0)).target(null, null));
        String detailA = "/api/programs/" + a.getId(), detailB = "/api/programs/" + b.getId();
        String me = signupAndLogin("student1"), other = signupAndLogin("student2");

        // 인증
        for (String path : new String[]{"/api/me", "/api/busy-times", "/api/participations", "/api/programs/matches", detailA}) {
            send(HttpMethod.GET, path, null, null).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
            send(HttpMethod.GET, path, "wrong", null).andExpect(status().isUnauthorized());
        }
        send(HttpMethod.POST, "/api/recommendations", null, "{\"message\":\"3점\"}").andExpect(status().isUnauthorized());
        send(HttpMethod.POST, "/api/recommendations", me, "{\"message\":\" \"}").andExpect(status().isBadRequest());
        String tagPath = "/api/recommendations/tags";
        send(HttpMethod.POST, tagPath, null, "{\"tags\":[\"취업\"]}").andExpect(status().isUnauthorized());
        send(HttpMethod.POST, tagPath, me, "{\"tags\":[]}").andExpect(status().isBadRequest());
        send(HttpMethod.POST, tagPath, me, "{\"tags\":[\" \"]}").andExpect(status().isBadRequest());
        // 표기가 같은 태그라 AI를 부르지 않는다
        send(HttpMethod.POST, tagPath, me, "{\"tags\":[\"진로\"]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].matchedTags[0]").value("진로")).andExpect(jsonPath("$.aiFailed").value(false));
        send(HttpMethod.POST, "/api/auth/login", null, "{\"loginId\":\"student1\",\"password\":\"nope\"}").andExpect(status().isUnauthorized());
        send(HttpMethod.PUT, "/api/me", me, """
                {"nickname":"새이름","department":"컴퓨터공학과","grade":2,"targetScore":4}""").andExpect(status().isOk());
        send(HttpMethod.GET, "/api/me", me, null).andExpect(jsonPath("$.grade").value(2)).andExpect(jsonPath("$.rankingOptIn").doesNotExist());

        // 시간표 -> 판정
        send(HttpMethod.GET, detailA, me, null).andExpect(jsonPath("$.status").value("AVAILABLE"));
        String busy = "{\"dayOfWeek\":\"%s\",\"startTime\":\"%s\",\"endTime\":\"%s\",\"type\":\"WORK\",\"title\":\"알바\"}";
        send(HttpMethod.POST, "/api/busy-times", me, busy.formatted(day.getDayOfWeek(), "15:00", "14:00"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_TIME"));
        send(HttpMethod.POST, "/api/busy-times", me, busy.formatted("FUNDAY", "13:00", "14:00"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_FORMAT"));
        String overlap = busy.formatted(day.getDayOfWeek(), "13:00", "15:00");
        String busyPath = "/api/busy-times/" + id(send(HttpMethod.POST, "/api/busy-times", me, overlap).andExpect(status().isCreated()));
        send(HttpMethod.GET, detailA, me, null).andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.reasons[0].code").value("TIME_CONFLICT"));
        send(HttpMethod.GET, detailA, other, null).andExpect(jsonPath("$.status").value("AVAILABLE"));
        send(HttpMethod.PUT, busyPath, other, overlap).andExpect(status().isForbidden());
        send(HttpMethod.DELETE, busyPath, other, null).andExpect(status().isForbidden());
        send(HttpMethod.PUT, busyPath, me, busy.formatted(day.getDayOfWeek(), "09:00", "10:00")).andExpect(status().isOk());
        send(HttpMethod.GET, detailA, me, null).andExpect(jsonPath("$.status").value("AVAILABLE"));
        send(HttpMethod.DELETE, busyPath, me, null).andExpect(status().isNoContent());
        send(HttpMethod.GET, "/api/busy-times", me, null).andExpect(jsonPath("$", hasSize(0)));

        // 신청 예정 -> 이수
        String add = "{\"programId\":" + a.getId() + "}";
        String mine = "/api/participations/" + id(send(HttpMethod.POST, "/api/participations", me, add).andExpect(status().isCreated()));
        send(HttpMethod.POST, "/api/participations", me, add).andExpect(status().isConflict());
        send(HttpMethod.GET, detailB, me, null).andExpect(jsonPath("$.reasons[0].code").value("PLANNED_CONFLICT"));
        send(HttpMethod.GET, detailA, me, null).andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.participationStatus").value("PLANNED"));
        String done = "{\"status\":\"COMPLETED\"}";
        send(HttpMethod.PATCH, mine, other, done).andExpect(status().isForbidden());
        send(HttpMethod.PATCH, mine, me, done).andExpect(status().isOk());
        send(HttpMethod.GET, "/api/participations", me, null)
                .andExpect(jsonPath("$.completedScore").value(2)).andExpect(jsonPath("$.plannedScore").value(0))
                .andExpect(jsonPath("$.remainingScore").value(2)).andExpect(jsonPath("$.items", hasSize(1)));

        // 신청 예정 취소: 본인의 신청 예정만 뺄 수 있고, 빼면 겹침 판정도 풀린다
        send(HttpMethod.DELETE, mine, me, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_PLANNED"));
        send(HttpMethod.PATCH, mine, me, "{\"status\":\"PLANNED\"}").andExpect(status().isOk());
        send(HttpMethod.DELETE, mine, null, null).andExpect(status().isUnauthorized());
        send(HttpMethod.DELETE, mine, other, null).andExpect(status().isForbidden());
        send(HttpMethod.GET, detailB, me, null).andExpect(jsonPath("$.status").value("UNAVAILABLE"));
        send(HttpMethod.DELETE, mine, me, null).andExpect(status().isNoContent());
        send(HttpMethod.DELETE, mine, me, null).andExpect(status().isNotFound());
        send(HttpMethod.GET, detailB, me, null).andExpect(jsonPath("$.status").value("AVAILABLE"));
        send(HttpMethod.GET, "/api/participations", me, null).andExpect(jsonPath("$.items", hasSize(0)));
        send(HttpMethod.POST, "/api/participations", me, add).andExpect(status().isCreated());

        send(HttpMethod.GET, "/api/programs/matches", me, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize((int) programs.count())));
        send(HttpMethod.GET, "/api/programs/999999", me, null).andExpect(status().isNotFound());

        // 기존 API는 로그인 없이 그대로 동작
        send(HttpMethod.GET, "/api/programs", null, null).andExpect(status().isOk()).andExpect(jsonPath("$[0].title").exists());
        send(HttpMethod.POST, "/api/programs/judge", null, "{\"department\":\"컴퓨터공학과\",\"grade\":1,\"busy\":[]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].reasons").isArray());
    }
}
