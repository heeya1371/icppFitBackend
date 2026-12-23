package com.icppfit.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.icppfit.backend.user.*;
import org.junit.jupiter.api.Test;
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

    private String tokenFor(String loginId, Role role) {
        User user = new User(loginId, auth.hashPassword("test-pass-1"), role);
        user.updateProfile("테스트", "컴퓨터공학과", 1, 5, false);
        users.save(user);
        return auth.login(loginId, "test-pass-1");
    }

    private ResultActions send(String path, String token, MediaType type, String body) throws Exception {
        var req = post(path).contentType(type).content(body);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return mvc.perform(req);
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
