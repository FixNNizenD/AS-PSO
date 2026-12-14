package com.aspso.mvp.auth.controller;

import com.aspso.mvp.auth.dto.AuthRequest;
import com.aspso.mvp.auth.dto.AuthResponse;
import com.aspso.mvp.auth.entity.User;
import com.aspso.mvp.auth.service.JwtService;
import com.aspso.mvp.common.dto.BaseResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthController(AuthenticationManager authenticationManager, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<BaseResponse<AuthResponse>> login(@RequestBody AuthRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
        );
        UserDetails userDetails = jwtService.loadUserByUsername(request.username());
        String token = jwtService.generateToken(
                new User(request.username(), "", userDetails.getAuthorities().iterator().next().getAuthority().replace("ROLE_", ""))
        );
        String role = jwtService.extractRole(token);
        return ResponseEntity.ok(BaseResponse.ok(new AuthResponse(token, role)));
    }
}
