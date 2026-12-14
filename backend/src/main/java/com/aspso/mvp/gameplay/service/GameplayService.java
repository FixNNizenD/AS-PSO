package com.aspso.mvp.gameplay.service;

import com.aspso.mvp.gameplay.dto.AnswerResult;
import com.aspso.mvp.gameplay.dto.AnswerSubmitRequest;
import com.aspso.mvp.gameplay.dto.GameplayStateDto;
import com.aspso.mvp.gameplay.entity.GameplayState;
import com.aspso.mvp.gameplay.repository.GameplayStateRepository;
import com.aspso.mvp.sessions.entity.CompetitionSession;
import com.aspso.mvp.sessions.entity.NodeAttempt;
import com.aspso.mvp.sessions.entity.SessionParticipant;
import com.aspso.mvp.sessions.repository.CompetitionSessionRepository;
import com.aspso.mvp.sessions.repository.NodeAttemptRepository;
import com.aspso.mvp.sessions.repository.SessionParticipantRepository;
import com.aspso.mvp.maps.entity.MapNode;
import com.aspso.mvp.maps.entity.MapEdge;
import com.aspso.mvp.maps.repository.MapNodeRepository;
import com.aspso.mvp.maps.repository.MapEdgeRepository;
import com.aspso.mvp.realtime.service.RealtimeService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
@Transactional
public class GameplayService {

    private final GameplayStateRepository gameplayStateRepository;
    private final SessionParticipantRepository participantRepository;
    private final CompetitionSessionRepository sessionRepository;
    private final MapNodeRepository mapNodeRepository;
    private final MapEdgeRepository mapEdgeRepository;
    private final NodeAttemptRepository nodeAttemptRepository;
    private final RealtimeService realtimeService;
    private final StringRedisTemplate redisTemplate;

    public GameplayService(GameplayStateRepository gameplayStateRepository,
                           SessionParticipantRepository participantRepository,
                           CompetitionSessionRepository sessionRepository,
                           MapNodeRepository mapNodeRepository,
                           MapEdgeRepository mapEdgeRepository,
                           NodeAttemptRepository nodeAttemptRepository,
                           RealtimeService realtimeService,
                           StringRedisTemplate redisTemplate) {
        this.gameplayStateRepository = gameplayStateRepository;
        this.participantRepository = participantRepository;
        this.sessionRepository = sessionRepository;
        this.mapNodeRepository = mapNodeRepository;
        this.mapEdgeRepository = mapEdgeRepository;
        this.nodeAttemptRepository = nodeAttemptRepository;
        this.realtimeService = realtimeService;
        this.redisTemplate = redisTemplate;
    }

    public AnswerResult submitAnswer(String guestToken, AnswerSubmitRequest request) {
        // Проверка идемпотентности
        if (nodeAttemptRepository.existsByRequestId(request.requestId())) {
            NodeAttempt existing = nodeAttemptRepository.findByRequestId(request.requestId())
                    .orElseThrow(() -> new IllegalStateException("Attempt not found"));
            GameplayState existingState = gameplayStateRepository.findByParticipantId(existing.getParticipantId())
                    .orElse(null);
            return buildAnswerResult(existing, existingState);
        }

        SessionParticipant participant = participantRepository.findByGuestToken(guestToken)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));

        GameplayState state = gameplayStateRepository.findByParticipantId(participant.getParticipantId())
                .orElseThrow(() -> new IllegalStateException("Gameplay state not found"));

        if (state.getFinished()) {
            throw new IllegalStateException("Participant already finished");
        }

        MapNode currentNode = mapNodeRepository.findById(state.getCurrentNodeId())
                .orElseThrow(() -> new IllegalArgumentException("Current node not found"));

        if (!currentNode.getNodeId().equals(request.nodeId())) {
            throw new IllegalArgumentException("Node ID does not match current node");
        }

        // Проверим правильность ответа (секрет на сервере)
        Map<String, Object> taskConfig = currentNode.getTaskConfig() != null ? currentNode.getTaskConfig() : Collections.emptyMap();
        Object correctAnswer = taskConfig.get("correctAnswer");
        boolean isCorrect = Objects.equals(correctAnswer, request.answer().get("selectedOption"));

        Integer pointsEarned = 0;
        String appliedPenalty = null;
        Long newCurrentNodeId = state.getCurrentNodeId();

        if (isCorrect) {
            // Начисление баллов
            Integer difficulty = currentNode.getDifficulty();
            Integer basePoints = currentNode.getPoints();
            Double difficultyCoeff = difficultyCoeff(difficulty);
            pointsEarned = (int) Math.round(basePoints * difficultyCoeff);

            // Бонус за скорость (если есть таймер)
            Long timeLimit = ((Number) taskConfig.getOrDefault("timeLimitSec", 0)).longValue();
            Integer timeSpent = request.answer().containsKey("timeSpentSec") ?
                    ((Number) request.answer().get("timeSpentSec")).intValue() : 0;
            if (timeLimit > 0) {
                Double speedBonus = basePoints * Math.max(0, 1.0 - (double) timeSpent / timeLimit);
                pointsEarned += speedBonus.intValue();
            }

            state.setScore(state.getScore() + pointsEarned);
            state.setCorrectAttempts(state.getCorrectAttempts() + 1);

            // Определим следующий узел
            CompetitionSession session = sessionRepository.findById(state.getSessionId())
                    .orElseThrow(() -> new IllegalArgumentException("Session not found"));
            List<MapNode> nextNodes = getNextNodes(session.getMapId(), state.getCurrentNodeId(), state.getBlockedEdgeIds());
            if (!nextNodes.isEmpty()) {
                newCurrentNodeId = nextNodes.get(0).getNodeId();
                state.setCurrentNodeId(newCurrentNodeId);
            } else {
                // Проверяем, является ли текущий узел финишем
                if ("FINISH".equals(currentNode.getNodeType())) {
                    state.setFinished(true);
                    state.setFinishedAt(Instant.now());
                    newCurrentNodeId = state.getCurrentNodeId();
                }
            }
        } else {
            state.setErrorCount(state.getErrorCount() + 1);
            appliedPenalty = applyPenalty(currentNode, state, participant);
            newCurrentNodeId = state.getCurrentNodeId();
        }

        state.setTotalAttempts(state.getTotalAttempts() + 1);
        state.setTotalTimeSec(state.getTotalTimeSec() +
                (request.answer().containsKey("timeSpentSec") ?
                        ((Number) request.answer().get("timeSpentSec")).intValue() : 0));

        // Сохраняем попытку
        NodeAttempt attempt = new NodeAttempt(
                request.nodeId(), participant.getParticipantId(),
                request.answer(), isCorrect, appliedPenalty, request.requestId()
        );
        nodeAttemptRepository.save(attempt);

        // Сохраняем состояние
        gameplayStateRepository.save(state);

        // Обновляем сессионного участника
        participant.setScore(state.getScore());
        participant.setErrorCount(state.getErrorCount());
        participant.setElapsedSec(state.getTotalTimeSec());
        participant.setTotalAttempts(state.getTotalAttempts());
        participant.setFinished(state.getFinished());
        participant.setCheckpointNodeId(state.getCheckpointNodeId());
        participant.setBlockedEdgeIds(state.getBlockedEdgeIds());
        participant.setCurrentNodeId(state.getCurrentNodeId());
        participantRepository.save(participant);

        // Публикуем событие в Redis и WebSocket
        String redisKey = "session:" + participant.getSessionId() + ":participant:" + participant.getParticipantId();
        redisTemplate.opsForValue().set(redisKey, serializeState(state), 30, TimeUnit.MINUTES);
        realtimeService.sendStateUpdate(participant.getSessionId(), participant.getParticipantId(), state);

        return new AnswerResult(
                isCorrect,
                pointsEarned,
                state.getScore(),
                appliedPenalty,
                newCurrentNodeId,
                isCorrect ? "Ответ верный. Баллы начислены." : "Ответ неверный. " + (appliedPenalty != null ? "Применён штраф: " + appliedPenalty : ""),
                state.getFinished()
        );
    }

    @Transactional(readOnly = true)
    public GameplayStateDto getState(String guestToken) {
        SessionParticipant participant = participantRepository.findByGuestToken(guestToken)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));

        GameplayState state = gameplayStateRepository.findByParticipantId(participant.getParticipantId())
                .orElseThrow(() -> new IllegalStateException("Gameplay state not found"));

        String taskType = null;
        String question = null;
        List<String> options = null;
        if (state.getCurrentNodeId() != null && !Boolean.TRUE.equals(state.getFinished())) {
            MapNode currentNode = mapNodeRepository.findById(state.getCurrentNodeId()).orElse(null);
            if (currentNode != null) {
                taskType = currentNode.getTaskType();
                Map<String, Object> taskConfig = currentNode.getTaskConfig() != null
                        ? currentNode.getTaskConfig() : Collections.emptyMap();
                Object questionValue = taskConfig.get("question");
                question = questionValue != null ? String.valueOf(questionValue) : null;
                Object optionsValue = taskConfig.get("options");
                if (optionsValue instanceof List<?> list) {
                    options = list.stream().map(String::valueOf).toList();
                }
            }
        }

        return new GameplayStateDto(
                participant.getParticipantId(),
                state.getSessionId(),
                state.getCurrentNodeId(),
                state.getCheckpointNodeId(),
                state.getScore(),
                state.getErrorCount(),
                state.getTotalAttempts(),
                state.getCorrectAttempts(),
                state.getFinished(),
                taskType,
                question,
                options,
                null
        );
    }

    public void initializeGameplayState(Long participantId, Long sessionId, Long startNodeId) {
        if (gameplayStateRepository.existsByParticipantId(participantId)) {
            return;
        }
        GameplayState state = new GameplayState(participantId, sessionId, startNodeId);
        gameplayStateRepository.save(state);
    }

    public void initializeGameplayState(String guestToken, Long startNodeId) {
        SessionParticipant participant = participantRepository.findByGuestToken(guestToken)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));
        Long resolvedStartNodeId = startNodeId != null ? startNodeId : resolveStartNodeId(participant);
        initializeGameplayState(participant.getParticipantId(), participant.getSessionId(), resolvedStartNodeId);
        GameplayState state = gameplayStateRepository.findByParticipantId(participant.getParticipantId())
                .orElseThrow(() -> new IllegalStateException("Gameplay state not found"));
        participant.setCurrentNodeId(state.getCurrentNodeId());
        participant.setCheckpointNodeId(state.getCheckpointNodeId());
        participantRepository.save(participant);
    }

    private Long resolveStartNodeId(SessionParticipant participant) {
        CompetitionSession session = sessionRepository.findById(participant.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));
        return mapNodeRepository.findByMapMapId(session.getMapId()).stream()
                .filter(node -> "START".equals(node.getNodeType()))
                .map(MapNode::getNodeId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Start node not found for session map"));
    }

    private String applyPenalty(MapNode currentNode, GameplayState state, SessionParticipant participant) {
        Map<String, Object> penaltyConfig = currentNode.getPenaltyConfig() != null ?
                currentNode.getPenaltyConfig() : Collections.emptyMap();

        String penaltyType = (String) penaltyConfig.getOrDefault("type", "none");

        switch (penaltyType) {
            case "score_reduction":
                Integer reduction = ((Number) penaltyConfig.getOrDefault("reduction", 0)).intValue();
                state.setScore(Math.max(0, state.getScore() - reduction));
                return "score_reduction:" + reduction;

            case "rollback":
                Long checkpointId = state.getCheckpointNodeId();
                if (checkpointId != null) {
                    state.setCurrentNodeId(checkpointId);
                    return "rollback:" + checkpointId;
                }
                return "rollback:none";

            case "block_edge":
                Long edgeToBlock = ((Number) penaltyConfig.getOrDefault("edgeId", 0)).longValue();
                if (state.getBlockedEdgeIds() == null) {
                    state.setBlockedEdgeIds(new HashMap<>());
                }
                state.getBlockedEdgeIds().put(edgeToBlock.toString(), true);
                return "block_edge:" + edgeToBlock;

            case "fallback":
                Long fallbackNodeId = ((Number) penaltyConfig.getOrDefault("fallbackNodeId", 0)).longValue();
                if (fallbackNodeId > 0) {
                    state.setCurrentNodeId(fallbackNodeId);
                    state.setCheckpointNodeId(fallbackNodeId);
                    return "fallback:" + fallbackNodeId;
                }
                return "fallback:none";

            case "retry":
            default:
                // Повторная попытка на том же узле
                return "retry";
        }
    }

    private List<MapNode> getNextNodes(Long mapId, Long currentNodeId, Map<String, Object> blockedEdgeIds) {
        // Получаем все рёбра из текущего узла, исключая заблокированные
        return getOutgoingEdges(currentNodeId, blockedEdgeIds).stream()
                .map(nodeId -> mapNodeRepository.findById(nodeId)
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();
    }

    private List<Long> getOutgoingEdges(Long fromNodeId, Map<String, Object> blockedEdgeIds) {
        List<MapEdge> edges = mapEdgeRepository.findByFromNodeId(fromNodeId);
        return edges.stream()
                .filter(edge -> blockedEdgeIds == null || !blockedEdgeIds.containsKey(edge.getEdgeId().toString()))
                .map(MapEdge::getToNodeId)
                .toList();
    }

    private Double difficultyCoeff(Integer difficulty) {
        return switch (difficulty) {
            case 1 -> 1.0;
            case 2 -> 1.5;
            case 3 -> 2.0;
            case 4 -> 2.5;
            case 5 -> 3.0;
            default -> 1.0;
        };
    }

    private AnswerResult buildAnswerResult(NodeAttempt existing, GameplayState state) {
        return new AnswerResult(
                existing.getIsCorrect(),
                0,
                state != null ? state.getScore() : 0,
                existing.getAppliedPenalty(),
                state != null ? state.getCurrentNodeId() : null,
                "Повторный запрос — результат из кэша",
                state != null && state.getFinished()
        );
    }

    private String serializeState(GameplayState state) {
        return "{\"participantId\":" + state.getParticipantId() +
                ",\"score\":" + state.getScore() +
                ",\"currentNodeId\":" + state.getCurrentNodeId() +
                ",\"finished\":" + state.getFinished() + "}";
    }
}
