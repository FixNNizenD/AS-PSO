package com.aspso.mvp.realtime.controller;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

@Controller
public class RealtimeController {

    @MessageMapping("/session/{sessionId}/answer")
    @SendTo("/topic/session/{sessionId}/state")
    public String handleAnswer(String message) {
        // WebSocket используется только для рассылки, ответы отправляются через HTTP
        return message;
    }
}
