package com.blinkstay.auth.controller;

import com.blinkstay.auth.dtos.ApiResponse;
import com.blinkstay.auth.dtos.LoginUserDto;
import com.blinkstay.auth.enums.RefreshOutcome;
import com.blinkstay.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<String>> authenticateUsernamePasswordController(@RequestBody LoginUserDto dto,
                                                                                      HttpServletResponse response) {
        authService.authUsernameAndPasswordService(dto.getUsername(), dto.getPassword(), Boolean.TRUE.equals(dto.getRememberMe()),
                response);

        ApiResponse<String> apiResponse = ApiResponse.<String>builder().success(true).message("Login Successful!")
                .data(null).build();

        return ResponseEntity.ok(apiResponse);
    }

    /**
     * Swaps the refresh cookie for a new access cookie and a new refresh cookie (rotation).
     */
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refreshController(HttpServletRequest request,
                                                                 HttpServletResponse response) {
        RefreshOutcome outcome = authService.refreshSession(request, response);
        if (outcome.isSuccess()) {
            return ResponseEntity.ok(Map.of("success", true, "message", "Session refreshed", "code", outcome.name()));
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("success", false, "message", "Your session " +
                "has ended. Please log in again.", "code", outcome.name()));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<String>> logoutController(HttpServletRequest request,
                                                                HttpServletResponse response) {
        String serviceResponse = authService.logoutService(request, response);
        ApiResponse<String> apiResponse = ApiResponse.<String>builder().success(true).message("Logout Successful!")
                .data(serviceResponse).build();

        return ResponseEntity.ok(apiResponse);
    }

    @PostMapping("/logout-all")
    public ResponseEntity<ApiResponse<String>> logoutAllController(@AuthenticationPrincipal UserDetails userDetails,
                                                                   HttpServletRequest request, HttpServletResponse response) {
        authService.logoutEverywhere(UUID.fromString(userDetails.getUsername()), request, response);
        return ResponseEntity.ok(ApiResponse.<String>builder().success(true).message("Logged out on all devices")
                .data(null).build());
    }
}
