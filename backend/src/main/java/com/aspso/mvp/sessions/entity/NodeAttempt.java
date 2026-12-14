package com.aspso.mvp.sessions.entity;

import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "node_attempts")
public class NodeAttempt extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attempt_id")
    private Long id;

    @Column(name = "node_id", nullable = false)
    private Long nodeId;

    @Column(name = "participant_id", nullable = false)
    private Long participantId;

    @Column(name = "submitted_answer", columnDefinition = "jsonb", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> submittedAnswer;

    @Column(name = "is_correct", nullable = false)
    private Boolean isCorrect;

    @Column(name = "applied_penalty", length = 64)
    private String appliedPenalty;

    @Column(name = "request_id", nullable = false, unique = true)
    private java.util.UUID requestId;

    public NodeAttempt() {}

    public NodeAttempt(Long nodeId, Long participantId, Map<String, Object> submittedAnswer,
                       Boolean isCorrect, String appliedPenalty, java.util.UUID requestId) {
        this.nodeId = nodeId;
        this.participantId = participantId;
        this.submittedAnswer = submittedAnswer;
        this.isCorrect = isCorrect;
        this.appliedPenalty = appliedPenalty;
        this.requestId = requestId;
    }

    public Long getNodeId() { return nodeId; }
    public void setNodeId(Long nodeId) { this.nodeId = nodeId; }
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getParticipantId() { return participantId; }
    public void setParticipantId(Long participantId) { this.participantId = participantId; }
    public Map<String, Object> getSubmittedAnswer() { return submittedAnswer; }
    public void setSubmittedAnswer(Map<String, Object> submittedAnswer) { this.submittedAnswer = submittedAnswer; }
    public Boolean getIsCorrect() { return isCorrect; }
    public void setIsCorrect(Boolean isCorrect) { this.isCorrect = isCorrect; }
    public String getAppliedPenalty() { return appliedPenalty; }
    public void setAppliedPenalty(String appliedPenalty) { this.appliedPenalty = appliedPenalty; }
    public java.util.UUID getRequestId() { return requestId; }
    public void setRequestId(java.util.UUID requestId) { this.requestId = requestId; }
}
