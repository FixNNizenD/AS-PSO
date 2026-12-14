package com.aspso.mvp.maps.repository;

import com.aspso.mvp.maps.entity.RouteMap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RouteMapRepository extends JpaRepository<RouteMap, Long> {
    List<RouteMap> findByAuthorUserId(Long authorId);
    Optional<RouteMap> findByMapIdAndAuthorUserId(Long mapId, Long authorId);
}
