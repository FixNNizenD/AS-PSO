package com.aspso.mvp.maps.controller;

import com.aspso.mvp.auth.entity.User;
import com.aspso.mvp.auth.repository.UserRepository;
import com.aspso.mvp.maps.dto.*;
import com.aspso.mvp.maps.service.MapService;
import com.aspso.mvp.common.dto.BaseResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/maps")
public class MapController {

    private final MapService mapService;
    private final UserRepository userRepository;

    public MapController(MapService mapService, UserRepository userRepository) {
        this.mapService = mapService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public ResponseEntity<BaseResponse<List<RouteMapDto>>> listMaps(@AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.listMaps(user.getUserId())));
    }

    @PostMapping
    public ResponseEntity<BaseResponse<RouteMapDto>> createMap(@AuthenticationPrincipal UserDetails userDetails,
                                                               @RequestBody CreateMapRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.createMap(user.getUserId(), request)));
    }

    @GetMapping("/{mapId}")
    public ResponseEntity<BaseResponse<RouteMapDto>> getMap(@AuthenticationPrincipal UserDetails userDetails,
                                                            @PathVariable Long mapId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.getMap(mapId, user.getUserId())));
    }

    @PutMapping("/{mapId}")
    public ResponseEntity<BaseResponse<RouteMapDto>> updateMap(@AuthenticationPrincipal UserDetails userDetails,
                                                               @PathVariable Long mapId,
                                                               @RequestBody UpdateMapRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.updateMap(mapId, user.getUserId(), request)));
    }

    @DeleteMapping("/{mapId}")
    public ResponseEntity<BaseResponse<Void>> deleteMap(@AuthenticationPrincipal UserDetails userDetails,
                                                        @PathVariable Long mapId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        mapService.deleteMap(mapId, user.getUserId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @PostMapping("/{mapId}/nodes")
    public ResponseEntity<BaseResponse<RouteMapDto>> addNode(@AuthenticationPrincipal UserDetails userDetails,
                                                             @PathVariable Long mapId,
                                                             @RequestBody AddNodeRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.addNode(mapId, user.getUserId(), request)));
    }

    @PostMapping("/{mapId}/edges")
    public ResponseEntity<BaseResponse<RouteMapDto>> addEdge(@AuthenticationPrincipal UserDetails userDetails,
                                                             @PathVariable Long mapId,
                                                             @RequestBody AddEdgeRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.addEdge(mapId, user.getUserId(), request)));
    }

    @PutMapping("/{mapId}/nodes/{nodeId}")
    public ResponseEntity<BaseResponse<RouteMapDto>> updateNode(@AuthenticationPrincipal UserDetails userDetails,
                                                                @PathVariable Long mapId,
                                                                @PathVariable Long nodeId,
                                                                @RequestBody UpdateNodeRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.updateNode(mapId, user.getUserId(), nodeId, request)));
    }

    @PutMapping("/{mapId}/edges/{edgeId}")
    public ResponseEntity<BaseResponse<RouteMapDto>> updateEdge(@AuthenticationPrincipal UserDetails userDetails,
                                                                @PathVariable Long mapId,
                                                                @PathVariable Long edgeId,
                                                                @RequestBody UpdateEdgeRequest request) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return ResponseEntity.ok(BaseResponse.ok(mapService.updateEdge(mapId, user.getUserId(), edgeId, request)));
    }

    @DeleteMapping("/{mapId}/nodes/{nodeId}")
    public ResponseEntity<BaseResponse<Void>> deleteNode(@AuthenticationPrincipal UserDetails userDetails,
                                                         @PathVariable Long mapId,
                                                         @PathVariable Long nodeId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        mapService.deleteNode(mapId, user.getUserId(), nodeId);
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @DeleteMapping("/{mapId}/edges/{edgeId}")
    public ResponseEntity<BaseResponse<Void>> deleteEdge(@AuthenticationPrincipal UserDetails userDetails,
                                                         @PathVariable Long mapId,
                                                         @PathVariable Long edgeId) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        mapService.deleteEdge(mapId, user.getUserId(), edgeId);
        return ResponseEntity.ok(BaseResponse.ok(null));
    }
}
