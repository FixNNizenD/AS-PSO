package com.aspso.mvp.maps.repository;

import com.aspso.mvp.maps.entity.MapEdge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MapEdgeRepository extends JpaRepository<MapEdge, Long> {
    List<MapEdge> findByMapMapId(Long mapId);
    List<MapEdge> findByFromNodeId(Long fromNodeId);
    void deleteByMapMapId(Long mapId);
    void deleteByFromNodeId(Long fromNodeId);
    void deleteByToNodeId(Long toNodeId);
}
