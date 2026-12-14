package com.aspso.mvp.maps.repository;

import com.aspso.mvp.maps.entity.MapNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MapNodeRepository extends JpaRepository<MapNode, Long> {
    List<MapNode> findByMapMapId(Long mapId);
    void deleteByMapMapId(Long mapId);
}
