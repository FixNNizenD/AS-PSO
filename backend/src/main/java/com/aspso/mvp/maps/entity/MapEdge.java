package com.aspso.mvp.maps.entity;

import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "map_edges")
public class MapEdge extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "edge_id")
    private Long edgeId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "map_id", nullable = false)
    private RouteMap map;

    @Column(name = "from_node_id", nullable = false)
    private Long fromNodeId;

    @Column(name = "to_node_id", nullable = false)
    private Long toNodeId;

    @Column(name = "is_blockable", nullable = false)
    private Boolean isBlockable = false;

    @Column(name = "condition_config", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> conditionConfig;

    public MapEdge() {}

    public MapEdge(RouteMap map, Long fromNodeId, Long toNodeId, Boolean isBlockable, Map<String, Object> conditionConfig) {
        this.map = map;
        this.fromNodeId = fromNodeId;
        this.toNodeId = toNodeId;
        this.isBlockable = isBlockable;
        this.conditionConfig = conditionConfig;
    }

    public RouteMap getMap() { return map; }
    public void setMap(RouteMap map) { this.map = map; }
    public Long getEdgeId() { return edgeId; }
    public void setEdgeId(Long edgeId) { this.edgeId = edgeId; }
    public Long getFromNodeId() { return fromNodeId; }
    public void setFromNodeId(Long fromNodeId) { this.fromNodeId = fromNodeId; }
    public Long getToNodeId() { return toNodeId; }
    public void setToNodeId(Long toNodeId) { this.toNodeId = toNodeId; }
    public Boolean getIsBlockable() { return isBlockable; }
    public void setIsBlockable(Boolean isBlockable) { this.isBlockable = isBlockable; }
    public Map<String, Object> getConditionConfig() { return conditionConfig; }
    public void setConditionConfig(Map<String, Object> conditionConfig) { this.conditionConfig = conditionConfig; }
}
