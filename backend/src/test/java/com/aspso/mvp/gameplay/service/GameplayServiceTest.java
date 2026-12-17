package com.aspso.mvp.gameplay.service;

import com.aspso.mvp.gameplay.dto.AnswerResult;
import com.aspso.mvp.gameplay.dto.AnswerSubmitRequest;
import com.aspso.mvp.gameplay.entity.GameplayState;
import com.aspso.mvp.gameplay.repository.GameplayStateRepository;
import com.aspso.mvp.maps.entity.MapNode;
import com.aspso.mvp.maps.entity.MapEdge;
import com.aspso.mvp.maps.repository.MapNodeRepository;
import com.aspso.mvp.maps.repository.MapEdgeRepository;
import com.aspso.mvp.realtime.service.RealtimeService;
import com.aspso.mvp.sessions.entity.SessionParticipant;
import com.aspso.mvp.sessions.repository.NodeAttemptRepository;
import com.aspso.mvp.sessions.repository.CompetitionSessionRepository;
import com.aspso.mvp.sessions.repository.SessionParticipantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@MockitoSettings(strictness = Strictness.LENIENT)
class GameplayServiceTest {

    @Mock
    private GameplayStateRepository stateRepository;

    @Mock
    private SessionParticipantRepository participantRepository;

    @Mock
    private CompetitionSessionRepository sessionRepository;

    @Mock
    private MapNodeRepository nodeRepository;

    @Mock
    private MapEdgeRepository edgeRepository;

    @Mock
    private NodeAttemptRepository attemptRepository;

    @Mock
    private RealtimeService realtimeService;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private GameplayService gameplayService;

    private static final String GUEST_TOKEN = "guest-token-123";
    private static final Long PARTICIPANT_ID = 1L;
    private static final Long SESSION_ID = 10L;
    private static final Long MAP_ID = 100L;
    private static final Long START_NODE_ID = 1L;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void shouldSubmitCorrectAnswerAndAdvance() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setScore(0);
        state.setTotalAttempts(0);
        state.setFinished(false);

        MapNode currentNode = node(START_NODE_ID, "MID", 10, 1, null);
        MapNode nextNode = node(2L, "FINISH", 0, 1, null);

        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));
        when(nodeRepository.findById(START_NODE_ID)).thenReturn(Optional.of(currentNode));
        when(sessionRepository.findById(SESSION_ID)).thenReturn(
                java.util.Optional.of(session(SESSION_ID, MAP_ID, "teacher-1")));
        when(edgeRepository.findByFromNodeId(START_NODE_ID)).thenReturn(List.of(
                edge(1L, START_NODE_ID, 2L, false)
        ));
        when(nodeRepository.findById(2L)).thenReturn(Optional.of(nextNode));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(stateRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(valueOperations).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "A", "timeSpentSec", 5)
        );

        // When
        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, request);

        // Then
        assertTrue(result.correct(), "Answer should be correct (correctAnswer=A matches selectedOption=A)");
        assertEquals(10, result.pointsEarned(), "Points should be basePoints * difficultyCoeff = 10 * 1.0 = 10");
        assertEquals(10, result.newScore(), "Score should be 10");
        assertEquals(2L, result.newCurrentNodeId(), "Should advance to next node (2)");
        assertFalse(result.finished(), "Not finished yet (next node is FINISH but state not yet updated in result)");

        verify(stateRepository, times(1)).save(any());
        verify(attemptRepository, times(1)).save(any());
    }

    @Test
    void shouldSubmitIncorrectAnswerAndApplyPenalty() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setScore(0);
        state.setTotalAttempts(0);
        state.setFinished(false);
        state.setCheckpointNodeId(START_NODE_ID);

        MapNode currentNode = node(START_NODE_ID, "MID", 10, 1,
                Map.of("type", "score_reduction", "reduction", 5));

        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));
        when(nodeRepository.findById(START_NODE_ID)).thenReturn(Optional.of(currentNode));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(stateRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(valueOperations).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "B") // wrong answer
        );

        // When
        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, request);

        // Then
        assertFalse(result.correct(), "Answer should be incorrect");
        assertEquals(0, result.newScore().intValue(), "Score stays at 0 after score_reduction from 0");
        assertEquals(1, state.getErrorCount(), "Error count should increment");
        assertNotNull(result.penalty(), "Penalty should be applied");
        assertTrue(result.penalty().startsWith("score_reduction"), "Should apply score_reduction penalty");

        verify(stateRepository, times(1)).save(any());
    }

    @Test
    void shouldAcceptNumberAnswerStoredAsNumber() {
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(false);
        MapNode currentNode = nodeWithTask(START_NODE_ID, "TASK", "NUMBER",
                Map.of("question", "2+2?", "correctAnswer", 4), 10, 1);
        MapNode nextNode = nodeWithTask(2L, "FINISH", null, Map.of(), 0, 1);
        mockSuccessfulSubmit(participant, state, currentNode, nextNode);

        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "4.0", "timeSpentSec", 1)));

        assertTrue(result.correct());
        assertEquals(2L, result.newCurrentNodeId());
    }

    @Test
    void shouldAcceptTextAnswer() {
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(false);
        MapNode currentNode = nodeWithTask(START_NODE_ID, "TASK", "TEXT",
                Map.of("question", "Capital?", "correctAnswer", "Paris"), 10, 1);
        MapNode nextNode = nodeWithTask(2L, "FINISH", null, Map.of(), 0, 1);
        mockSuccessfulSubmit(participant, state, currentNode, nextNode);

        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "Paris", "timeSpentSec", 1)));

        assertTrue(result.correct());
    }

    @Test
    void shouldAcceptAnyMarkedCorrectOptionInSingleChoice() {
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(false);
        MapNode currentNode = nodeWithTask(START_NODE_ID, "TASK", "SINGLE_CHOICE",
                Map.of("question", "Pick one", "options", List.of("A", "B", "C"),
                        "correctAnswers", List.of("A", "B"), "correctAnswer", "A"), 10, 1);
        MapNode nextNode = nodeWithTask(2L, "FINISH", null, Map.of(), 0, 1);
        mockSuccessfulSubmit(participant, state, currentNode, nextNode);

        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "B", "timeSpentSec", 1)));

        assertTrue(result.correct());
    }

    @Test
    void shouldAcceptMultiChoiceOnlyWhenAllCorrectSelected() {
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(false);
        MapNode currentNode = nodeWithTask(START_NODE_ID, "TASK", "MULTI_CHOICE",
                Map.of("question", "Pick all", "options", List.of("A", "B", "C"),
                        "correctAnswers", List.of("A", "C"), "correctAnswer", "A"), 10, 1);
        MapNode nextNode = nodeWithTask(2L, "FINISH", null, Map.of(), 0, 1);
        mockSuccessfulSubmit(participant, state, currentNode, nextNode);

        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOptions", List.of("C", "A"), "timeSpentSec", 1)));

        assertTrue(result.correct());
        assertEquals(2L, result.newCurrentNodeId());
    }

    @Test
    void shouldRejectPartialMultiChoice() {
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(false);
        MapNode currentNode = nodeWithTask(START_NODE_ID, "TASK", "MULTI_CHOICE",
                Map.of("question", "Pick all", "options", List.of("A", "B", "C"),
                        "correctAnswers", List.of("A", "C"), "correctAnswer", "A"), 10, 1);

        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));
        when(nodeRepository.findById(START_NODE_ID)).thenReturn(Optional.of(currentNode));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(stateRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(valueOperations).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));

        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOptions", List.of("A"), "timeSpentSec", 1)));

        assertFalse(result.correct());
        assertEquals(1, state.getErrorCount());
    }

    @Test
    void shouldReturnCachedResultForDuplicateRequestId() {
        // Given
        UUID requestId = UUID.randomUUID();
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);

        when(attemptRepository.existsByRequestId(requestId)).thenReturn(true);
        when(attemptRepository.findByRequestId(requestId))
                .thenReturn(Optional.of(attempt(true, requestId, "penalty")));

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                requestId, START_NODE_ID,
                Map.of("selectedOption", "A")
        );

        // When
        AnswerResult result = gameplayService.submitAnswer(GUEST_TOKEN, request);

        // Then
        assertTrue(result.correct(), "Should return cached result");
        assertEquals("Повторный запрос — результат из кэша", result.message(), "Should indicate cached result");
        verify(stateRepository, never()).save(any());
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void shouldThrowWhenParticipantNotFound() {
        // Given
        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN))
                .thenReturn(Optional.empty());

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "A")
        );

        // When / Then
        assertThrows(IllegalArgumentException.class,
                () -> gameplayService.submitAnswer(GUEST_TOKEN, request));
    }

    @Test
    void shouldThrowWhenGameplayStateNotFound() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID))
                .thenReturn(Optional.empty());

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "A")
        );

        // When / Then
        assertThrows(IllegalStateException.class,
                () -> gameplayService.submitAnswer(GUEST_TOKEN, request));
    }

    @Test
    void shouldThrowWhenAlreadyFinished() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(true);
        state.setScore(50);

        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                UUID.randomUUID(), START_NODE_ID,
                Map.of("selectedOption", "A")
        );

        // When / Then
        assertThrows(IllegalStateException.class,
                () -> gameplayService.submitAnswer(GUEST_TOKEN, request));
    }

    @Test
    void shouldThrowWhenNodeIdMismatch() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setFinished(false);

        MapNode currentNode = node(START_NODE_ID, "MID", 10, 1, null);

        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));
        when(nodeRepository.findById(START_NODE_ID)).thenReturn(Optional.of(currentNode));

        AnswerSubmitRequest request = new AnswerSubmitRequest(
                UUID.randomUUID(), 999L, // wrong node ID
                Map.of("selectedOption", "A")
        );

        // When / Then
        assertThrows(IllegalArgumentException.class,
                () -> gameplayService.submitAnswer(GUEST_TOKEN, request));
    }

    @Test
    void shouldInitializeGameplayState() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        when(stateRepository.existsByParticipantId(PARTICIPANT_ID)).thenReturn(false);
        when(stateRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // When
        gameplayService.initializeGameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);

        // Then
        verify(stateRepository, times(1)).save(any());
    }

    @Test
    void shouldNotReinitializeExistingGameplayState() {
        // Given
        when(stateRepository.existsByParticipantId(PARTICIPANT_ID)).thenReturn(true);

        // When
        gameplayService.initializeGameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);

        // Then
        verify(stateRepository, never()).save(any());
    }

    @Test
    void shouldGetState() {
        // Given
        SessionParticipant participant = participant(PARTICIPANT_ID, SESSION_ID, "Alice", GUEST_TOKEN);
        GameplayState state = new GameplayState(PARTICIPANT_ID, SESSION_ID, START_NODE_ID);
        state.setId(100L);
        state.setScore(42);
        state.setErrorCount(2);
        state.setTotalAttempts(5);
        state.setCorrectAttempts(3);
        state.setFinished(false);

        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));
        when(sessionRepository.findById(SESSION_ID)).thenReturn(
                java.util.Optional.of(session(SESSION_ID, MAP_ID, "teacher-1")));
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of());
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of());

        // When
        var result = gameplayService.getState(GUEST_TOKEN);

        // Then
        assertEquals(PARTICIPANT_ID, result.participantId());
        assertEquals(START_NODE_ID, result.currentNodeId());
        assertEquals(42, result.score());
        assertEquals(2, result.errorCount());
        assertEquals(5, result.totalAttempts());
        assertEquals(3, result.correctAttempts());
        assertFalse(result.finished());
    }

    // --- Test helpers ---

    private static SessionParticipant participant(Long id, Long sessionId, String name, String token) {
        SessionParticipant p = new SessionParticipant();
        p.setParticipantId(id);
        p.setSessionId(sessionId);
        p.setDisplayName(name);
        p.setGuestToken(token);
        return p;
    }

    private static MapNode node(Long id, String type, Integer points, Integer difficulty, Map<String, Object> penaltyConfig) {
        MapNode n = new MapNode();
        n.setNodeId(id);
        n.setNodeType(type);
        n.setPoints(points);
        n.setDifficulty(difficulty);
        n.setPenaltyConfig(penaltyConfig);
        n.setTaskConfig(Map.of("correctAnswer", "A"));
        return n;
    }

    private static MapNode nodeWithTask(Long id, String type, String taskType,
                                         Map<String, Object> taskConfig, Integer points, Integer difficulty) {
        MapNode n = new MapNode();
        n.setNodeId(id);
        n.setNodeType(type);
        n.setTaskType(taskType);
        n.setTaskConfig(taskConfig);
        n.setPoints(points);
        n.setDifficulty(difficulty);
        n.setPenaltyConfig(Map.of("type", "retry"));
        return n;
    }

    private void mockSuccessfulSubmit(SessionParticipant participant, GameplayState state,
                                      MapNode currentNode, MapNode nextNode) {
        when(attemptRepository.existsByRequestId(any())).thenReturn(false);
        when(participantRepository.findByGuestToken(GUEST_TOKEN)).thenReturn(Optional.of(participant));
        when(stateRepository.findByParticipantId(PARTICIPANT_ID)).thenReturn(Optional.of(state));
        when(nodeRepository.findById(START_NODE_ID)).thenReturn(Optional.of(currentNode));
        when(sessionRepository.findById(SESSION_ID)).thenReturn(
                java.util.Optional.of(session(SESSION_ID, MAP_ID, "teacher-1")));
        when(edgeRepository.findByFromNodeId(START_NODE_ID)).thenReturn(List.of(
                edge(1L, START_NODE_ID, nextNode.getNodeId(), false)
        ));
        when(nodeRepository.findById(nextNode.getNodeId())).thenReturn(Optional.of(nextNode));
        when(attemptRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(stateRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(valueOperations).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
    }

    private static MapEdge edge(Long id, Long from, Long to, Boolean blockable) {
        MapEdge e = new MapEdge();
        e.setEdgeId(id);
        e.setFromNodeId(from);
        e.setToNodeId(to);
        e.setIsBlockable(blockable);
        return e;
    }

    private static com.aspso.mvp.sessions.entity.CompetitionSession session(Long id, Long mapId, String teacherId) {
        var s = new com.aspso.mvp.sessions.entity.CompetitionSession();
        s.setSessionId(id);
        s.setMapId(mapId);
        s.setTeacherId(Long.valueOf(teacherId.replace("teacher-", "")));
        return s;
    }

    private static com.aspso.mvp.sessions.entity.NodeAttempt attempt(boolean correct, UUID requestId, String penalty) {
        var a = new com.aspso.mvp.sessions.entity.NodeAttempt();
        a.setIsCorrect(correct);
        a.setRequestId(requestId);
        a.setAppliedPenalty(penalty);
        return a;
    }
}
