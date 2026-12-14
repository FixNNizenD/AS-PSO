package com.aspso.mvp.gameplay.repository;

import com.aspso.mvp.gameplay.entity.GameplayState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GameplayStateRepository extends JpaRepository<GameplayState, Long> {
    Optional<GameplayState> findByParticipantId(Long participantId);
    boolean existsByParticipantId(Long participantId);
}
