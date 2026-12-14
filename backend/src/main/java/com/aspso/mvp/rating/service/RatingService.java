package com.aspso.mvp.rating.service;

import com.aspso.mvp.rating.dto.RatingDto;
import com.aspso.mvp.rating.dto.RatingEntry;
import com.aspso.mvp.sessions.entity.CompetitionSession;
import com.aspso.mvp.sessions.entity.SessionParticipant;
import com.aspso.mvp.sessions.repository.SessionParticipantRepository;
import com.aspso.mvp.sessions.repository.CompetitionSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class RatingService {

    private final SessionParticipantRepository participantRepository;
    private final CompetitionSessionRepository sessionRepository;

    public RatingService(SessionParticipantRepository participantRepository,
                         CompetitionSessionRepository sessionRepository) {
        this.participantRepository = participantRepository;
        this.sessionRepository = sessionRepository;
    }

    public RatingDto calculateRating(Long sessionId) {
        CompetitionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found"));

        List<SessionParticipant> participants = participantRepository.findBySessionId(sessionId);

        // Расчёт рейтинговых очков для каждого участника
        List<RatingEntry> entries = participants.stream()
                .map(p -> calculateEntry(p, session))
                .sorted(Comparator
                        .comparing(RatingEntry::compositeRating, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(RatingEntry::score, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(RatingEntry::errorCount, Comparator.naturalOrder())
                        .thenComparing(RatingEntry::elapsedSec, Comparator.naturalOrder()))
                .collect(Collectors.toList());

        // Присвоение мест с учётом равенства
        Integer place = 1;
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0 && !Objects.equals(entries.get(i).compositeRating(), entries.get(i - 1).compositeRating())) {
                place = i + 1;
            }
            entries.set(i, new RatingEntry(
                    place,
                    entries.get(i).displayName(),
                    entries.get(i).isGuest(),
                    entries.get(i).compositeRating(),
                    entries.get(i).score(),
                    entries.get(i).errorCount(),
                    entries.get(i).totalAttempts(),
                    entries.get(i).elapsedSec(),
                    entries.get(i).finished()
            ));
        }

        Map<String, Object> weights = session.getWeightsConfig() != null ?
                session.getWeightsConfig() : Map.of("w_p", 0.50, "w_v", 0.30, "w_a", 0.00, "w_l", 0.20);

        return new RatingDto(sessionId, entries, weights);
    }

    private RatingEntry calculateEntry(SessionParticipant p, CompetitionSession session) {
        Double compositeRating = p.getCompositeRating();
        if (compositeRating == null) {
            Double w_p = getWeight(session.getWeightsConfig(), "w_p", 0.50);
            Double w_v = getWeight(session.getWeightsConfig(), "w_v", 0.30);
            Double w_a = getWeight(session.getWeightsConfig(), "w_a", 0.00);
            Double w_l = getWeight(session.getWeightsConfig(), "w_l", 0.20);

            // K_p — нормализованные баллы (относительно максимума в сессии)
            // K_v — нормализованная скорость
            // K_l — нормализованная штрафная нагрузка
            // A — точность

            // Упрощённый расчёт для MVP: используется score как K_p
            Double k_p = (double) p.getScore();
            Double k_v = p.getElapsedSec() > 0 ? 100.0 / p.getElapsedSec() : 0.0;
            Double k_l = (double) p.getErrorCount();

            Double a = p.getTotalAttempts() > 0 ?
                    100.0 * p.getTotalAttempts() / (p.getTotalAttempts() + p.getErrorCount()) : null;

            compositeRating = w_p * k_p + w_v * k_v + (w_a != 0 && a != null ? w_a * a : 0.0) + w_l * (100 - k_l);
        }

        return new RatingEntry(
                null, // place will be set later
                p.getDisplayName(),
                p.getUserId() == null,
                compositeRating,
                p.getScore(),
                p.getErrorCount(),
                p.getTotalAttempts(),
                p.getElapsedSec(),
                p.getFinished() != null && p.getFinished()
        );
    }

    private Double getWeight(Map<String, Object> config, String key, Double defaultValue) {
        if (config == null) return defaultValue;
        Object val = config.get(key);
        if (val instanceof Number) return ((Number) val).doubleValue();
        return defaultValue;
    }
}
