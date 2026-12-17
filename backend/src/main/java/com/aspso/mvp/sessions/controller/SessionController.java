package com.aspso.mvp.sessions.controller;

import com.aspso.mvp.auth.entity.User;
import com.aspso.mvp.auth.repository.UserRepository;
import com.aspso.mvp.sessions.dto.*;
import com.aspso.mvp.sessions.service.SessionService;
import com.aspso.mvp.common.dto.BaseResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService sessionService;
    private final UserRepository userRepository;

    public SessionController(SessionService sessionService, UserRepository userRepository) {
        this.sessionService = sessionService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public ResponseEntity<BaseResponse<List<SessionDto>>> listSessions(@AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(sessionService.listSessions(user.getUserId())));
    }

    @PostMapping
    public ResponseEntity<BaseResponse<SessionDto>> createSession(@AuthenticationPrincipal UserDetails userDetails,
                                                                  @RequestBody CreateSessionRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(sessionService.createSession(user.getUserId(), request)));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<BaseResponse<SessionDto>> getSession(@AuthenticationPrincipal UserDetails userDetails,
                                                               @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(sessionService.getSession(sessionId, user.getUserId())));
    }

    @PostMapping("/{sessionId}/start")
    public ResponseEntity<BaseResponse<Void>> startSession(@AuthenticationPrincipal UserDetails userDetails,
                                                           @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        sessionService.startSession(sessionId, user.getUserId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @PostMapping("/{sessionId}/finish")
    public ResponseEntity<BaseResponse<Void>> finishSession(@AuthenticationPrincipal UserDetails userDetails,
                                                            @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        sessionService.finishSession(sessionId, user.getUserId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @PostMapping("/{sessionId}/cancel")
    public ResponseEntity<BaseResponse<Void>> cancelSession(@AuthenticationPrincipal UserDetails userDetails,
                                                            @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        sessionService.cancelSession(sessionId, user.getUserId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<BaseResponse<Void>> deleteSession(@AuthenticationPrincipal UserDetails userDetails,
                                                            @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        sessionService.deleteSession(sessionId, user.getUserId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @PostMapping("/{sessionId}/open")
    public ResponseEntity<BaseResponse<Void>> openRoom(@AuthenticationPrincipal UserDetails userDetails,
                                                       @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        sessionService.openRoomForJoining(sessionId, user.getUserId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @PostMapping("/participants/join")
    public ResponseEntity<BaseResponse<JoinSessionResponse>> joinSession(
            @RequestBody JoinSessionRequest request) {
        JoinSessionResponse response = sessionService.joinSession(request.roomCode(), request.displayName());
        return ResponseEntity.ok(BaseResponse.ok(response));
    }

    @GetMapping("/{sessionId}/participants")
    public ResponseEntity<BaseResponse<List<ParticipantDto>>> getParticipants(@AuthenticationPrincipal UserDetails userDetails,
                                                                              @PathVariable Long sessionId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(sessionService.getParticipants(sessionId, user.getUserId())));
    }

    @GetMapping("/participants/me")
    public ResponseEntity<BaseResponse<ParticipantDto>> getMe(@RequestParam String guestToken) {
        return ResponseEntity.ok(BaseResponse.ok(sessionService.getParticipantByToken(guestToken)));
    }
}
