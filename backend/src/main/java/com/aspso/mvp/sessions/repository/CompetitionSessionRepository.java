package com.aspso.mvp.sessions.repository;

import com.aspso.mvp.sessions.entity.CompetitionSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompetitionSessionRepository extends JpaRepository<CompetitionSession, Long> {
    List<CompetitionSession> findByTeacherId(Long teacherId);
    Optional<CompetitionSession> findByRoomCode(String roomCode);
    boolean existsByRoomCode(String roomCode);
    boolean existsByMapId(Long mapId);
}
