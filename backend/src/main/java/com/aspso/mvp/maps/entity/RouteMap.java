package com.aspso.mvp.maps.entity;

import com.aspso.mvp.auth.entity.User;
import com.aspso.mvp.common.entity.Auditable;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "route_maps")
public class RouteMap extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "map_id")
    private Long mapId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false)
    private Boolean isValid = false;

    @ManyToOne(optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    public RouteMap() {}

    public RouteMap(String title, User author) {
        this.title = title;
        this.author = author;
    }

    public Long getMapId() { return mapId; }
    public void setMapId(Long mapId) { this.mapId = mapId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Boolean getIsValid() { return isValid; }
    public void setIsValid(Boolean isValid) { this.isValid = isValid; }
    public User getAuthor() { return author; }
    public void setAuthor(User author) { this.author = author; }
}
