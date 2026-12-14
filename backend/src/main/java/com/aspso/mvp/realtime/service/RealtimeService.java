package com.aspso.mvp.realtime.service;

import com.aspso.mvp.gameplay.entity.GameplayState;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class RealtimeService {

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void sendStateUpdate(Long sessionId, Long participantId, GameplayState state) {
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/state",
                Map.of("participantId", participantId, "state", state));
    }

    public void sendLeaderboardUpdate(Long sessionId, Object leaderboard) {
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/leaderboard", leaderboard);
    }

    public void sendSessionStatus(Long sessionId, String status) {
        messagingTemplate.convertAndSend("/topic/session/" + sessionId + "/status", status);
    }
}
