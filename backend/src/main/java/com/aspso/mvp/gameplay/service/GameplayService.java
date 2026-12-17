package com.aspso.mvp.gameplay.service;

import com.aspso.mvp.gameplay.dto.AnswerResult;
import com.aspso.mvp.gameplay.dto.AnswerSubmitRequest;
import com.aspso.mvp.gameplay.dto.GameplayStateDto;
import com.aspso.mvp.gameplay.dto.MapEdgeInfo;
import com.aspso.mvp.gameplay.dto.MapNodeInfo;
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

import java.math.BigDecimal;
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
        boolean isCorrect = isAnswerCorrect(currentNode.getTaskType(), taskConfig, request.answer());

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

            // Определим следующие узлы
            CompetitionSession session = sessionRepository.findById(state.getSessionId())
                    .orElseThrow(() -> new IllegalArgumentException("Session not found"));
            List<MapNode> nextNodes = getNextNodes(session.getMapId(), state.getCurrentNodeId(), state.getBlockedEdgeIds());

            if (nextNodes.isEmpty()) {
                // Нет переходов — проверяем финиш
                if ("FINISH".equals(currentNode.getNodeType())) {
                    state.setFinished(true);
                    state.setFinishedAt(Instant.now());
                    newCurrentNodeId = state.getCurrentNodeId();
                }
            } else if (nextNodes.size() == 1) {
                // Один переход — идем автоматически
                newCurrentNodeId = nextNodes.get(0).getNodeId();
                state.setCurrentNodeId(newCurrentNodeId);
            } else {
                // Несколько переходов — участник должен выбрать маршрут
                state.setAwaitingRouteChoice(true);
                newCurrentNodeId = state.getCurrentNodeId();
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
                state.getFinished(),
                Boolean.TRUE.equals(state.getAwaitingRouteChoice())
        );
    }

    @Transactional
    public void chooseRoute(String guestToken, Long nodeId) {
        SessionParticipant participant = participantRepository.findByGuestToken(guestToken)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));

        GameplayState state = gameplayStateRepository.findByParticipantId(participant.getParticipantId())
                .orElseThrow(() -> new IllegalStateException("Gameplay state not found"));

        if (!Boolean.TRUE.equals(state.getAwaitingRouteChoice())) {
            throw new IllegalStateException("Нет ожидаемого выбора маршрута");
        }

        CompetitionSession session = sessionRepository.findById(state.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));

        List<MapNode> nextNodes = getNextNodes(session.getMapId(), state.getCurrentNodeId(), state.getBlockedEdgeIds());
        MapNode target = nextNodes.stream()
                .filter(n -> n.getNodeId().equals(nodeId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Недопустимый выбор маршрута"));

        state.setCurrentNodeId(nodeId);
        state.setAwaitingRouteChoice(false);

        if ("FINISH".equals(target.getNodeType())) {
            state.setFinished(true);
            state.setFinishedAt(Instant.now());
        }

        gameplayStateRepository.save(state);

        participant.setCurrentNodeId(state.getCurrentNodeId());
        participant.setFinished(state.getFinished());
        participantRepository.save(participant);

        String redisKey = "session:" + participant.getSessionId() + ":participant:" + participant.getParticipantId();
        redisTemplate.opsForValue().set(redisKey, serializeState(state), 30, TimeUnit.MINUTES);
        realtimeService.sendStateUpdate(participant.getSessionId(), participant.getParticipantId(), state);
    }

    @Transactional(readOnly = true)
    public GameplayStateDto getState(String guestToken) {
        SessionParticipant participant = participantRepository.findByGuestToken(guestToken)
                .orElseThrow(() -> new IllegalArgumentException("Participant not found"));

        GameplayState state = gameplayStateRepository.findByParticipantId(participant.getParticipantId())
                .orElseThrow(() -> new IllegalStateException("Gameplay state not found"));

        CompetitionSession session = sessionRepository.findById(state.getSessionId())
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));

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

        List<MapNode> allMapNodes = mapNodeRepository.findByMapMapId(session.getMapId()).stream()
                .sorted(Comparator.comparing(MapNode::getNodeId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        Map<Long, Integer> numberById = new HashMap<>();
        for (int i = 0; i < allMapNodes.size(); i++) {
            numberById.put(allMapNodes.get(i).getNodeId(), i + 1);
        }

        List<MapNodeInfo> routeOptions = null;
        if (Boolean.TRUE.equals(state.getAwaitingRouteChoice()) && state.getCurrentNodeId() != null) {
            List<MapNode> candidates = getNextNodes(session.getMapId(), state.getCurrentNodeId(), state.getBlockedEdgeIds());
            routeOptions = candidates.stream()
                    .map(n -> new MapNodeInfo(n.getNodeId(), numberById.get(n.getNodeId()), n.getNodeType(), displayTitle(n)))
                    .toList();
        }

        List<MapNodeInfo> mapNodes = allMapNodes.stream()
                .map(n -> new MapNodeInfo(
                        n.getNodeId(),
                        numberById.get(n.getNodeId()),
                        n.getNodeType(),
                        displayTitle(n)
                ))
                .toList();

        List<MapEdgeInfo> mapEdges = mapEdgeRepository.findByMapMapId(session.getMapId()).stream()
                .map(e -> new MapEdgeInfo(e.getFromNodeId(), e.getToNodeId()))
                .toList();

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
                null,
                state.getAwaitingRouteChoice(),
                session.getStatus(),
                routeOptions,
                mapNodes,
                mapEdges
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
                Long fallbackNodeId = ((Number) penaltyConfig.getOrDefault("fallbackNodeId", 0)).longValue();

                MapEdge edgeEntity = mapEdgeRepository.findById(edgeToBlock).orElse(null);
                if (edgeEntity == null || !Boolean.TRUE.equals(edgeEntity.getIsBlockable())) {
                    return "block_edge:skipped";
                }
                // Ребро к резервному узлу блокировать нельзя — оно всегда должно оставаться доступным.
                MapNode toNode = mapNodeRepository.findById(edgeEntity.getToNodeId()).orElse(null);
                if (toNode != null && isReserveNode(toNode)) {
                    return "block_edge:skipped_reserve";
                }
                if (state.getBlockedEdgeIds() == null) {
                    state.setBlockedEdgeIds(new HashMap<>());
                }
                state.getBlockedEdgeIds().put(edgeToBlock.toString(), true);

                // Если после блокировки не осталось доступных переходов — срабатывает fallback.
                List<MapNode> availableNext = getNextNodes(currentNode.getMap().getMapId(),
                        currentNode.getNodeId(), state.getBlockedEdgeIds());
                if (availableNext.isEmpty() && fallbackNodeId > 0) {
                    state.setCurrentNodeId(fallbackNodeId);
                    state.setCheckpointNodeId(fallbackNodeId);
                    return "block_edge+fallback:" + edgeToBlock + "->" + fallbackNodeId;
                }
                return "block_edge:" + edgeToBlock;

            case "fallback":
                Long fbNodeId = ((Number) penaltyConfig.getOrDefault("fallbackNodeId", 0)).longValue();
                if (fbNodeId > 0) {
                    state.setCurrentNodeId(fbNodeId);
                    state.setCheckpointNodeId(fbNodeId);
                    return "fallback:" + fbNodeId;
                }
                return "fallback:none";

            case "retry":
            default:
                // Повторная попытка на том же узле
                return "retry";
        }
    }

    private List<MapNode> getNextNodes(Long mapId, Long currentNodeId, Map<String, Object> blockedEdgeIds) {
        List<MapEdge> edges = mapEdgeRepository.findByFromNodeId(currentNodeId);
        return edges.stream()
                .filter(edge -> {
                    MapNode toNode = mapNodeRepository.findById(edge.getToNodeId()).orElse(null);
                    // Рёбра к резервным/тренировочным узлам никогда не блокируются — они всегда доступны.
                    if (toNode != null && isReserveNode(toNode)) {
                        return true;
                    }
                    return blockedEdgeIds == null || !blockedEdgeIds.containsKey(edge.getEdgeId().toString());
                })
                .map(edge -> mapNodeRepository.findById(edge.getToNodeId())
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();
    }

    private boolean isReserveNode(MapNode node) {
        String type = node.getNodeType();
        return "RESERVE".equals(type) || "TRAINING".equals(type);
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

    private boolean isAnswerCorrect(String taskType, Map<String, Object> taskConfig, Map<String, Object> answer) {
        Set<String> correctAnswers = correctAnswers(taskConfig);
        if (correctAnswers.isEmpty()) return false;

        if ("MULTI_CHOICE".equals(taskType)) {
            return selectedAnswers(answer).equals(correctAnswers);
        }

        String selected = selectedAnswer(answer);
        if (selected == null) return false;
        if ("NUMBER".equals(taskType)) {
            BigDecimal selectedNumber = parseDecimal(selected);
            return selectedNumber != null && correctAnswers.stream()
                    .map(this::parseDecimal)
                    .filter(Objects::nonNull)
                    .anyMatch(correct -> correct.compareTo(selectedNumber) == 0);
        }
        return correctAnswers.contains(normalizeAnswer(selected));
    }

    private Set<String> correctAnswers(Map<String, Object> taskConfig) {
        Set<String> result = new LinkedHashSet<>();
        Object multiple = taskConfig != null ? taskConfig.get("correctAnswers") : null;
        if (multiple instanceof Collection<?> values) {
            values.forEach(value -> {
                String normalized = normalizeAnswer(value);
                if (!normalized.isEmpty()) result.add(normalized);
            });
        }
        Object single = taskConfig != null ? taskConfig.get("correctAnswer") : null;
        if (single != null) {
            String normalized = normalizeAnswer(single);
            if (!normalized.isEmpty()) result.add(normalized);
        }
        // Legacy configs may contain one comma-separated answer only when no list was provided.
        return result;
    }

    private String selectedAnswer(Map<String, Object> answer) {
        if (answer == null) return null;
        Object value = answer.get("selectedOption");
        if (value == null) value = answer.get("answer");
        if (value == null) value = answer.get("textAnswer");
        return value == null ? null : normalizeAnswer(value);
    }

    private Set<String> selectedAnswers(Map<String, Object> answer) {
        Set<String> result = new LinkedHashSet<>();
        if (answer == null) return result;
        Object values = answer.get("selectedOptions");
        if (values == null) values = answer.get("selectedOption");
        if (values instanceof Collection<?> collection) {
            collection.forEach(value -> {
                String normalized = normalizeAnswer(value);
                if (!normalized.isEmpty()) result.add(normalized);
            });
        } else {
            String selected = selectedAnswer(answer);
            if (selected != null && !selected.isEmpty()) result.add(selected);
        }
        return result;
    }

    private String normalizeAnswer(Object value) {
        if (value == null) return "";
        String text = String.valueOf(value).trim();
        BigDecimal number = parseDecimal(text);
        return number != null ? number.stripTrailingZeros().toPlainString() : text;
    }

    private BigDecimal parseDecimal(String text) {
        if (text == null) return null;
        try {
            return new BigDecimal(text.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String displayTitle(MapNode node) {
        if (node.getTitle() != null && !node.getTitle().isBlank()) return node.getTitle().trim();
        if (node.getTaskConfig() != null && node.getTaskConfig().get("question") != null) {
            String question = String.valueOf(node.getTaskConfig().get("question")).trim();
            if (!question.isBlank()) return question;
        }
        return node.getNodeType();
    }

    private AnswerResult buildAnswerResult(NodeAttempt existing, GameplayState state) {
        return new AnswerResult(
                existing.getIsCorrect(),
                0,
                state != null ? state.getScore() : 0,
                existing.getAppliedPenalty(),
                state != null ? state.getCurrentNodeId() : null,
                "Повторный запрос — результат из кэша",
                state != null && state.getFinished(),
                state != null && Boolean.TRUE.equals(state.getAwaitingRouteChoice())
        );
    }

    private String serializeState(GameplayState state) {
        return "{\"participantId\":" + state.getParticipantId() +
                ",\"score\":" + state.getScore() +
                ",\"currentNodeId\":" + state.getCurrentNodeId() +
                ",\"finished\":" + state.getFinished() + "}";
    }
}
