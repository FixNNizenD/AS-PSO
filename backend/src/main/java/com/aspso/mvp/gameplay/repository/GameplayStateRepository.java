package com.aspso.mvp.gameplay.repository;

import com.aspso.mvp.gameplay.entity.GameplayState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface GameplayStateRepository extends JpaRepository<GameplayState, Long> {
    Optional<GameplayState> findByParticipantId(Long participantId);
    boolean existsByParticipantId(Long participantId);

    @Transactional
    @Modifying
    @Query("delete from GameplayState g where g.currentNodeId in ?1 or g.checkpointNodeId in ?1")
    void deleteByNodeIds(List<Long> nodeIds);
}
