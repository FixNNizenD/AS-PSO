package com.aspso.mvp.rating.service;

import com.aspso.mvp.rating.dto.RatingDto;
import com.aspso.mvp.rating.dto.RatingEntry;
import com.aspso.mvp.sessions.entity.SessionParticipant;
import com.aspso.mvp.sessions.entity.CompetitionSession;
import com.aspso.mvp.sessions.repository.SessionParticipantRepository;
import com.aspso.mvp.sessions.repository.CompetitionSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@MockitoSettings(strictness = Strictness.LENIENT)
class RatingServiceTest {

    @Mock
    private SessionParticipantRepository participantRepository;

    @Mock
    private CompetitionSessionRepository sessionRepository;

    @InjectMocks
    private RatingService ratingService;

    private static final Long SESSION_ID = 10L;

    @BeforeEach
    void setUp() {
        // No additional setup needed
    }

    @Test
    void shouldCalculateRatingForFinishedSession() {
        // Given
        CompetitionSession session = session(SESSION_ID, 1L, "teacher-1",
                Map.of("w_p", 0.50, "w_v", 0.30, "w_a", 0.00, "w_l", 0.20));
        when(sessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));

        SessionParticipant p1 = participant(1L, SESSION_ID, "Alice", null, 100, 0, 5, 120, true);
        SessionParticipant p2 = participant(2L, SESSION_ID, "Bob", null, 80, 2, 6, 150, true);
        SessionParticipant p3 = participant(3L, SESSION_ID, "Charlie", 99L, 60, 1, 4, 90, false);

        when(participantRepository.findBySessionId(SESSION_ID))
                .thenReturn(List.of(p1, p2, p3));

        // When
        RatingDto result = ratingService.calculateRating(SESSION_ID);

        // Then
        assertEquals(SESSION_ID, result.sessionId());
        assertEquals(3, result.entries().size());
        // Alice should be first (highest score)
        assertEquals("Alice", result.entries().get(0).displayName());
        assertEquals(1, result.entries().get(0).place());
        assertTrue(result.entries().get(0).finished());

        // Charlie should be last (lowest score)
        assertEquals("Charlie", result.entries().get(2).displayName());
        assertFalse(result.entries().get(2).isGuest()); // Charlie has userId=99, so not a guest
    }

    @Test
    void shouldRankTiedParticipantsSamePlace() {
        // Given
        CompetitionSession session = session(SESSION_ID, 1L, "teacher-1", Map.of());
        when(sessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));

        SessionParticipant p1 = participant(1L, SESSION_ID, "Alice", null, 100, 0, 5, 100, true);
        SessionParticipant p2 = participant(2L, SESSION_ID, "Bob", null, 100, 0, 5, 100, true); // same score
        SessionParticipant p3 = participant(3L, SESSION_ID, "Charlie", null, 50, 0, 3, 200, true);

        when(participantRepository.findBySessionId(SESSION_ID))
                .thenReturn(List.of(p1, p2, p3));

        // When
        RatingDto result = ratingService.calculateRating(SESSION_ID);

        // Then
        assertEquals(3, result.entries().size());
        // Alice and Bob tied -> both place 1
        assertEquals(1, result.entries().get(0).place());
        assertEquals(1, result.entries().get(1).place());
        // Charlie is next -> place 3 (skipping 2)
        assertEquals(3, result.entries().get(2).place());
    }

    @Test
    void shouldSortByCompositeRatingDescending() {
        // Given
        CompetitionSession session = session(SESSION_ID, 1L, "teacher-1", Map.of());
        when(sessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));

        SessionParticipant low = participant(1L, SESSION_ID, "Low", null, 30, 0, 2, 300, true);
        SessionParticipant high = participant(2L, SESSION_ID, "High", null, 90, 0, 5, 60, true);

        when(participantRepository.findBySessionId(SESSION_ID))
                .thenReturn(List.of(low, high));

        // When
        RatingDto result = ratingService.calculateRating(SESSION_ID);

        // Then
        assertEquals(2, result.entries().size());
        assertEquals("High", result.entries().get(0).displayName());
        assertEquals("Low", result.entries().get(1).displayName());
    }

    @Test
    void shouldThrowWhenSessionNotFound() {
        // Given
        when(sessionRepository.findById(999L)).thenReturn(Optional.empty());

        // When / Then
        assertThrows(IllegalArgumentException.class,
                () -> ratingService.calculateRating(999L));
    }

    @Test
    void shouldUseDefaultWeightsWhenConfigNull() {
        // Given
        CompetitionSession session = session(SESSION_ID, 1L, "teacher-1", null);
        when(sessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));

        SessionParticipant p1 = participant(1L, SESSION_ID, "Alice", null, 100, 0, 5, 100, true);
        when(participantRepository.findBySessionId(SESSION_ID)).thenReturn(List.of(p1));

        // When
        RatingDto result = ratingService.calculateRating(SESSION_ID);

        // Then
        assertNotNull(result.weights());
        assertEquals(0.50, result.weights().get("w_p"));
        assertEquals(0.30, result.weights().get("w_v"));
    }

    @Test
    void shouldHandleNoParticipants() {
        // Given
        CompetitionSession session = session(SESSION_ID, 1L, "teacher-1", Map.of());
        when(sessionRepository.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(participantRepository.findBySessionId(SESSION_ID)).thenReturn(List.of());

        // When
        RatingDto result = ratingService.calculateRating(SESSION_ID);

        // Then
        assertNotNull(result.entries());
        assertTrue(result.entries().isEmpty());
    }

    // --- Test helpers ---

    private static CompetitionSession session(Long id, Long mapId, String teacherId, Map<String, Object> weights) {
        CompetitionSession s = new CompetitionSession();
        s.setSessionId(id);
        s.setMapId(mapId);
        s.setTeacherId(Long.valueOf(teacherId.replace("teacher-", "")));
        s.setWeightsConfig(weights);
        return s;
    }

    private static SessionParticipant participant(Long id, Long sessionId, String name, Long userId,
                                                  Integer score, Integer errorCount, Integer attempts,
                                                  Integer elapsedSec, Boolean finished) {
        SessionParticipant p = new SessionParticipant();
        p.setParticipantId(id);
        p.setSessionId(sessionId);
        p.setDisplayName(name);
        p.setUserId(userId); // null = guest
        p.setScore(score);
        p.setErrorCount(errorCount);
        p.setTotalAttempts(attempts);
        p.setElapsedSec(elapsedSec);
        p.setFinished(finished);
        return p;
    }
}
