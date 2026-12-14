package com.aspso.mvp.sessions.entity;

import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "competition_sessions")
public class CompetitionSession extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "session_id")
    private Long sessionId;

    @Column(name = "classroom_id")
    private Long classroomId;

    @Column(name = "map_id", nullable = false)
    private Long mapId;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "room_code", nullable = false, unique = true, length = 32)
    private String roomCode;

    @Column(name = "duration_sec", nullable = false)
    private Integer durationSec;

    @Column(name = "weights_config", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> weightsConfig;

    @Column(nullable = false, length = 32)
    private String status = "PREPARING";

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    public CompetitionSession() {}

    public CompetitionSession(Long mapId, Long teacherId, String roomCode, Integer durationSec, Map<String, Object> weightsConfig) {
        this.mapId = mapId;
        this.teacherId = teacherId;
        this.roomCode = roomCode;
        this.durationSec = durationSec;
        this.weightsConfig = weightsConfig;
        this.status = "PREPARING";
    }

    public Long getClassroomId() { return classroomId; }
    public void setClassroomId(Long classroomId) { this.classroomId = classroomId; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Long getMapId() { return mapId; }
    public void setMapId(Long mapId) { this.mapId = mapId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public Integer getDurationSec() { return durationSec; }
    public void setDurationSec(Integer durationSec) { this.durationSec = durationSec; }
    public Map<String, Object> getWeightsConfig() { return weightsConfig; }
    public void setWeightsConfig(Map<String, Object> weightsConfig) { this.weightsConfig = weightsConfig; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
}
