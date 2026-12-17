package com.aspso.mvp.gameplay.entity;

import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "gameplay_state")
public class GameplayState extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "participant_id", nullable = false, unique = true)
    private Long participantId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "current_node_id")
    private Long currentNodeId;

    @Column(name = "checkpoint_node_id")
    private Long checkpointNodeId;

    @Column(name = "blocked_edge_ids", columnDefinition = "jsonb", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> blockedEdgeIds = new HashMap<>();

    @Column(nullable = false)
    private Integer score = 0;

    @Column(name = "error_count", nullable = false)
    private Integer errorCount = 0;

    @Column(name = "total_time_sec", nullable = false)
    private Integer totalTimeSec = 0;

    @Column(name = "correct_attempts", nullable = false)
    private Integer correctAttempts = 0;

    @Column(name = "total_attempts", nullable = false)
    private Integer totalAttempts = 0;

    @Column(name = "finished", nullable = false)
    private Boolean finished = false;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "awaiting_route_choice", nullable = false)
    private Boolean awaitingRouteChoice = false;

    public GameplayState() {}

    public GameplayState(Long participantId, Long sessionId, Long startNodeId) {
        this.participantId = participantId;
        this.sessionId = sessionId;
        this.currentNodeId = startNodeId;
        this.checkpointNodeId = startNodeId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getParticipantId() { return participantId; }
    public void setParticipantId(Long participantId) { this.participantId = participantId; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Long getCurrentNodeId() { return currentNodeId; }
    public void setCurrentNodeId(Long currentNodeId) { this.currentNodeId = currentNodeId; }
    public Long getCheckpointNodeId() { return checkpointNodeId; }
    public void setCheckpointNodeId(Long checkpointNodeId) { this.checkpointNodeId = checkpointNodeId; }
    public Map<String, Object> getBlockedEdgeIds() { return blockedEdgeIds; }
    public void setBlockedEdgeIds(Map<String, Object> blockedEdgeIds) { this.blockedEdgeIds = blockedEdgeIds; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public Integer getErrorCount() { return errorCount; }
    public void setErrorCount(Integer errorCount) { this.errorCount = errorCount; }
    public Integer getTotalTimeSec() { return totalTimeSec; }
    public void setTotalTimeSec(Integer totalTimeSec) { this.totalTimeSec = totalTimeSec; }
    public Integer getCorrectAttempts() { return correctAttempts; }
    public void setCorrectAttempts(Integer correctAttempts) { this.correctAttempts = correctAttempts; }
    public Integer getTotalAttempts() { return totalAttempts; }
    public void setTotalAttempts(Integer totalAttempts) { this.totalAttempts = totalAttempts; }
    public Boolean getFinished() { return finished; }
    public void setFinished(Boolean finished) { this.finished = finished; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public Boolean getAwaitingRouteChoice() { return awaitingRouteChoice; }
    public void setAwaitingRouteChoice(Boolean awaitingRouteChoice) { this.awaitingRouteChoice = awaitingRouteChoice; }
}
