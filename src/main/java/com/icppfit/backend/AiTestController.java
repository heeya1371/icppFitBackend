package com.icppfit.backend;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AiTestController {

    private final ChatClient chatClient;

    public AiTestController(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @PostMapping("/api/ai-test")
    public String test(@RequestBody String notice) {
        return chatClient.prompt()
                .system("대학 비교과 공지에서 title, place, startAt, endAt, targetDepartments, grade, score를 JSON으로만 출력한다. 없는 값은 null.")
                .user(notice)
                .call()
                .content();
    }
}