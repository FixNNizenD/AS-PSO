package com.aspso.mvp.sessions.repository;

import com.aspso.mvp.sessions.entity.NodeAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NodeAttemptRepository extends JpaRepository<NodeAttempt, Long> {
    Optional<NodeAttempt> findByRequestId(UUID requestId);
    List<NodeAttempt> findByParticipantId(Long participantId);
    boolean existsByRequestId(UUID requestId);
}
