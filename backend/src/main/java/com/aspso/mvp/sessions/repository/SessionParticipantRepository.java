package com.aspso.mvp.sessions.repository;

import com.aspso.mvp.sessions.entity.SessionParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface SessionParticipantRepository extends JpaRepository<SessionParticipant, Long> {
    List<SessionParticipant> findBySessionId(Long sessionId);
    Optional<SessionParticipant> findByGuestToken(String guestToken);
    boolean existsByParticipantIdAndSessionId(Long participantId, Long sessionId);
    boolean existsByGuestToken(String guestToken);

    @Transactional
    @Modifying
    @Query("delete from SessionParticipant p where p.sessionId = ?1")
    void deleteBySessionId(Long sessionId);
}
