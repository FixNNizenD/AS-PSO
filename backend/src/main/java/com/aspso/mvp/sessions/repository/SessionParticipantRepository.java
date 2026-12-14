package com.aspso.mvp.sessions.repository;

import com.aspso.mvp.sessions.entity.SessionParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SessionParticipantRepository extends JpaRepository<SessionParticipant, Long> {
    List<SessionParticipant> findBySessionId(Long sessionId);
    Optional<SessionParticipant> findByGuestToken(String guestToken);
    Optional<SessionParticipant> findByParticipantIdAndSessionId(Long participantId, Long sessionId);
    boolean existsByGuestToken(String guestToken);
}
