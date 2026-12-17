package com.aspso.mvp.maps.entity;

import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "map_nodes")
public class MapNode extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "node_id")
    private Long nodeId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "map_id", nullable = false)
    private RouteMap map;

    @Column(name = "node_type", nullable = false, length = 32)
    private String nodeType;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "task_type", length = 32)
    private String taskType;

    @Column(name = "task_config", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> taskConfig;

    @Column(name = "difficulty", nullable = false)
    private Integer difficulty;

    @Column(nullable = false)
    private Integer points = 0;

    @Column(name = "penalty_config", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> penaltyConfig;

    public MapNode() {}

    public MapNode(RouteMap map, String title, String nodeType, String taskType, Map<String, Object> taskConfig,
                   Integer difficulty, Integer points, Map<String, Object> penaltyConfig) {
        this.map = map;
        this.title = title;
        this.nodeType = nodeType;
        this.taskType = taskType;
        this.taskConfig = taskConfig;
        this.difficulty = difficulty;
        this.points = points;
        this.penaltyConfig = penaltyConfig;
    }

    public MapNode(RouteMap map, String nodeType, String taskType, Map<String, Object> taskConfig,
                   Integer difficulty, Integer points, Map<String, Object> penaltyConfig) {
        this(map, null, nodeType, taskType, taskConfig, difficulty, points, penaltyConfig);
    }

    public RouteMap getMap() { return map; }
    public void setMap(RouteMap map) { this.map = map; }
    public Long getNodeId() { return nodeId; }
    public void setNodeId(Long nodeId) { this.nodeId = nodeId; }
    public String getNodeType() { return nodeType; }
    public void setNodeType(String nodeType) { this.nodeType = nodeType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }
    public Map<String, Object> getTaskConfig() { return taskConfig; }
    public void setTaskConfig(Map<String, Object> taskConfig) { this.taskConfig = taskConfig; }
    public Integer getDifficulty() { return difficulty; }
    public void setDifficulty(Integer difficulty) { this.difficulty = difficulty; }
    public Integer getPoints() { return points; }
    public void setPoints(Integer points) { this.points = points; }
    public Map<String, Object> getPenaltyConfig() { return penaltyConfig; }
    public void setPenaltyConfig(Map<String, Object> penaltyConfig) { this.penaltyConfig = penaltyConfig; }
}
