package com.aspso.mvp.sessions.entity;

import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "session_participants")
public class SessionParticipant extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "participant_id")
    private Long participantId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 100)
    private String displayName;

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

    @Column(name = "elapsed_sec", nullable = false)
    private Integer elapsedSec = 0;

    @Column(name = "composite_rating")
    private Double compositeRating;

    @Column(name = "total_attempts", nullable = false)
    private Integer totalAttempts = 0;

    @Column(name = "is_finished", nullable = false)
    private Boolean finished = false;

    @Column(name = "guest_token", nullable = false, unique = true, length = 64)
    private String guestToken;

    public SessionParticipant() {}

    public SessionParticipant(Long sessionId, Long userId, String displayName, String guestToken) {
        this.sessionId = sessionId;
        this.userId = userId;
        this.displayName = displayName;
        this.guestToken = guestToken;
    }

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Long getParticipantId() { return participantId; }
    public void setParticipantId(Long participantId) { this.participantId = participantId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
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
    public Integer getElapsedSec() { return elapsedSec; }
    public void setElapsedSec(Integer elapsedSec) { this.elapsedSec = elapsedSec; }
    public Double getCompositeRating() { return compositeRating; }
    public void setCompositeRating(Double compositeRating) { this.compositeRating = compositeRating; }
    public Integer getTotalAttempts() { return totalAttempts; }
    public void setTotalAttempts(Integer totalAttempts) { this.totalAttempts = totalAttempts; }
    public Boolean getFinished() { return finished; }
    public void setFinished(Boolean finished) { this.finished = finished; }
    public String getGuestToken() { return guestToken; }
    public void setGuestToken(String guestToken) { this.guestToken = guestToken; }
}
