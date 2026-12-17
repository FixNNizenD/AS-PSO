package com.aspso.mvp.sessions.service;

import com.aspso.mvp.sessions.entity.CompetitionSession;
import com.aspso.mvp.sessions.entity.SessionParticipant;
import com.aspso.mvp.sessions.repository.CompetitionSessionRepository;
import com.aspso.mvp.sessions.repository.SessionParticipantRepository;
import com.aspso.mvp.sessions.dto.*;
import com.aspso.mvp.maps.entity.MapNode;
import com.aspso.mvp.maps.repository.MapNodeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class SessionService {

    private final CompetitionSessionRepository sessionRepository;
    private final SessionParticipantRepository participantRepository;
    private final MapNodeRepository mapNodeRepository;

    public SessionService(CompetitionSessionRepository sessionRepository,
                          SessionParticipantRepository participantRepository,
                          MapNodeRepository mapNodeRepository) {
        this.sessionRepository = sessionRepository;
        this.participantRepository = participantRepository;
        this.mapNodeRepository = mapNodeRepository;
    }

    public List<SessionDto> listSessions(Long teacherId) {
        return sessionRepository.findByTeacherId(teacherId).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public SessionDto createSession(Long teacherId, CreateSessionRequest request) {
        String roomCode = generateRoomCode();
        while (sessionRepository.existsByRoomCode(roomCode)) {
            roomCode = generateRoomCode();
        }

        CompetitionSession session = new CompetitionSession(
                request.mapId(), teacherId, roomCode, request.durationSec(),
                request.weightsConfig() != null ? request.weightsConfig() : Map.of("w_p", 0.50, "w_v", 0.30, "w_a", 0.00, "w_l", 0.20)
        );
        session = sessionRepository.save(session);
        return toDto(session);
    }

    public SessionDto getSession(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        return toDto(session);
    }

    @Transactional
    public void startSession(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        if (!"PREPARING".equals(session.getStatus()) && !"WAITING".equals(session.getStatus())) {
            throw new IllegalStateException("Session cannot be started from status: " + session.getStatus());
        }
        session.setStatus("ACTIVE");
        session.setStartedAt(Instant.now());
        sessionRepository.save(session);
    }

    @Transactional
    public void finishSession(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        session.setStatus("FINISHED");
        session.setEndedAt(Instant.now());
        sessionRepository.save(session);
    }

    @Transactional
    public void cancelSession(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        session.setStatus("CANCELLED");
        session.setEndedAt(Instant.now());
        sessionRepository.save(session);
    }

    @Transactional
    public void deleteSession(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        // Удалять можно только завершённые соревнования, чтобы не терять
        // активную игровую историю участников.
        if (!"FINISHED".equals(session.getStatus()) && !"CANCELLED".equals(session.getStatus())) {
            throw new IllegalStateException("Session can be deleted only from status FINISHED or CANCELLED, current: " + session.getStatus());
        }
        // Удаляем участников сессии явно (FK без ON DELETE CASCADE), а затем саму сессию.
        participantRepository.deleteBySessionId(sessionId);
        sessionRepository.delete(session);
    }

    @Transactional
    public JoinSessionResponse joinSession(String roomCode, String displayName) {
        CompetitionSession session = sessionRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!"WAITING".equals(session.getStatus()) && !"PREPARING".equals(session.getStatus())) {
            throw new IllegalStateException("Session is not open for joining");
        }

        String guestToken = UUID.randomUUID().toString().replace("-", "");
        while (participantRepository.existsByGuestToken(guestToken)) {
            guestToken = UUID.randomUUID().toString().replace("-", "");
        }

        SessionParticipant participant = new SessionParticipant(
                session.getSessionId(), null, displayName, guestToken
        );
        participant = participantRepository.save(participant);

        return new JoinSessionResponse(participant.getParticipantId(), guestToken, session.getRoomCode());
    }

    public List<ParticipantDto> getParticipants(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        return participantRepository.findBySessionId(sessionId).stream()
                .map(this::toParticipantDto)
                .collect(Collectors.toList());
    }

    public ParticipantDto getParticipantByToken(String guestToken) {
        SessionParticipant participant = participantRepository.findByGuestToken(guestToken)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));
        return toParticipantDto(participant);
    }

    @Transactional
    public void setParticipantStartNode(Long participantId, Long startNodeId) {
        SessionParticipant participant = participantRepository.findById(participantId)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));
        participant.setCurrentNodeId(startNodeId);
        participant.setCheckpointNodeId(startNodeId);
        participantRepository.save(participant);
    }

    public void openRoomForJoining(Long sessionId, Long teacherId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        if (!session.getTeacherId().equals(teacherId)) {
            throw new IllegalArgumentException("Access denied");
        }
        session.setStatus("WAITING");
        sessionRepository.save(session);
    }

    private SessionDto toDto(CompetitionSession session) {
        return new SessionDto(
                session.getSessionId(), session.getMapId(), session.getTeacherId(),
                session.getRoomCode(), session.getDurationSec(), session.getWeightsConfig(),
                session.getStatus(), session.getStartedAt(), session.getEndedAt()
        );
    }

    private ParticipantDto toParticipantDto(SessionParticipant p) {
        return new ParticipantDto(
                p.getParticipantId(), p.getDisplayName(), p.getCurrentNodeId(),
                p.getScore(), p.getErrorCount(), p.getTotalAttempts(), p.getElapsedSec(),
                Boolean.TRUE.equals(p.getFinished())
                        || (p.getCurrentNodeId() != null && isFinishNode(p.getCurrentNodeId()))
        );
    }

    private boolean isFinishNode(Long nodeId) {
        return mapNodeRepository.findById(nodeId)
                .map(n -> "FINISH".equals(n.getNodeType()))
                .orElse(false);
    }

    private String generateRoomCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(8);
        Random random = new Random();
        for (int i = 0; i < 8; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
