package com.blinkstay.auth.controller;

import com.blinkstay.auth.dtos.*;
import com.blinkstay.auth.service.AuthService;
import com.blinkstay.auth.service.UserService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v2/user")
@RequiredArgsConstructor
@Slf4j
@SecurityRequirement(name = "Bearer Authentication")
@Validated
public class UserController {
    private final UserService userService;

    private final AuthService authService;

    // ==========================================
    // PUBLIC / REGISTRATION ENDPOINTS
    // ==========================================
    @PostMapping(value = "/register-init", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<String>> initiateRegistration(
            @Valid @RequestPart("userData") @Parameter(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = AddUserDto.class))) AddUserDto dto,
            @NotNull(message = "Profile image is required") @RequestPart(value = "profileImg", required = true) MultipartFile profileImg) {
        try {
            String serviceResponse = userService.initiateUserRegistration(dto, profileImg);

            return ResponseEntity.ok(ApiResponse.<String>builder().success(true).message("User registration")
                    .data(serviceResponse).build());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<UserResponseDto>> verifyOtp(@RequestBody EmailOtpVerifyDto dto) {
        UserResponseDto userResponseDto = userService.verifyOtpAndRegister(dto.getEmail(), dto.getOtp());
        ApiResponse<UserResponseDto> apiResponse = ApiResponse.<UserResponseDto>builder().success(true)
                .message("User registered").data(userResponseDto).build();
        return ResponseEntity.status(HttpStatus.CREATED).body(apiResponse);
    }

    // ==========================================
    // LOGGED-IN USER ENDPOINTS ("/me")
    // Safe: Uses JWT Authentication Principal
    // ==========================================

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponseDto>> getMyProfile(@AuthenticationPrincipal UserDetails userDetails) {
        UUID currentUserId = UUID.fromString(userDetails.getUsername());
        UserResponseDto userDto = userService.getUserById(currentUserId);

        return ResponseEntity.ok(ApiResponse.<UserResponseDto>builder().success(true)
                .message("User profile fetched successfully").data(userDto).build());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<PageResponseDto<UserResponseDto>>> getAllUsers(Pageable pageable) {

        PageResponseDto<UserResponseDto> pagedUsers = userService.getAllUsers(pageable);

        return ResponseEntity.ok(ApiResponse.of(true, "Users retrieved successfully", pagedUsers));
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<UserResponseDto>> getUserById(@PathVariable("userId") UUID userId) {
        UserResponseDto userResponseDto = userService.getUserById(userId);
        ApiResponse<UserResponseDto> apiResponse = ApiResponse.<UserResponseDto>builder().success(true)
                .message("Response").data(userResponseDto).build();

        return ResponseEntity.ok(apiResponse);
    }

    @GetMapping("/email/{email}") // Now it's GET /api/v2/user/email/{email}
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<UserResponseDto>> getUserByEmail(@PathVariable("email") String email) {
        UserResponseDto userResponseDto = userService.getUserByEmail(email);
        ApiResponse<UserResponseDto> apiResponse = ApiResponse.<UserResponseDto>builder().success(true)
                .message("Response").data(userResponseDto).build();

        return ResponseEntity.ok(apiResponse);
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<String>> deleteUser(@PathVariable UUID userId) {
        String serviceResponse = userService.deleteUserById(userId);
        ApiResponse<String> apiResponse = ApiResponse.<String>builder().success(true).message("User deletion")
                .data(serviceResponse).build();

        return ResponseEntity.ok(apiResponse);
    }

    // BULK DELETE user images
    @DeleteMapping("/images/bulk")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<Integer>> deleteMultipleImages(@RequestBody List<UUID> userIds) {
        userService.deleteMultipleUserImage(userIds);
        ApiResponse<Integer> apiResponse = ApiResponse.<Integer>builder().success(true)
                .message("Images deleted successfully in bulk").data(userIds.size()).build();
        return ResponseEntity.ok(apiResponse);
    }

    // Get image details (for debugging)
    @GetMapping("/{userId}/image-details")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<?>> getImageDetails(@PathVariable("userId") UUID userId) {
        Map<String, Object> serviceResponse = userService.getImageDetails(userId);
        ApiResponse<Map<String, Object>> apiResponse = ApiResponse.<Map<String, Object>>builder().success(true)
                .message("Image details").data(serviceResponse).build();
        return ResponseEntity.ok(apiResponse);
    }

    @PatchMapping("/me")
    public ResponseEntity<ApiResponse<UserResponseDto>> updateMyProfile(@AuthenticationPrincipal UserDetails ud,
                                                                        @Valid @RequestBody UpdateProfileDto dto) {
        UserResponseDto res = userService.updateProfile(UUID.fromString(ud.getUsername()), dto);
        return ResponseEntity
                .ok(ApiResponse.<UserResponseDto>builder().success(true).message("Profile updated").data(res).build());
    }

    @PutMapping(value = "/me/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<UserResponseDto>> updateMyProfileImage(@AuthenticationPrincipal UserDetails ud,
                                                                             @RequestParam("image") MultipartFile image) {
        UserResponseDto res = userService.updateProfileImage(UUID.fromString(ud.getUsername()), image);
        return ResponseEntity.ok(ApiResponse.<UserResponseDto>builder().success(true).message("Profile image updated")
                .data(res).build());
    }

    @PutMapping("/me/password")
    public ResponseEntity<ApiResponse<String>> changeMyPassword(@AuthenticationPrincipal UserDetails ud,
                                                                @Valid @RequestBody ChangePasswordDto dto, HttpServletResponse response) {
        userService.changePassword(UUID.fromString(ud.getUsername()), dto.getCurrentPassword(), dto.getNewPassword());
        authService.reissueSession(ud, response); // other devices are logged out, this one stays in
        return ResponseEntity
                .ok(ApiResponse.<String>builder().success(true).message("Password changed").data(null).build());
    }

    @DeleteMapping("/me/image")
    public ResponseEntity<ApiResponse<UserResponseDto>> deleteMyImage(@AuthenticationPrincipal UserDetails ud) {
        UserResponseDto res = userService.deleteProfileImage(UUID.fromString(ud.getUsername()));
        return ResponseEntity.ok(ApiResponse.<UserResponseDto>builder().success(true).message("Profile image deleted")
                .data(res).build());
    }

    @DeleteMapping("/me")
    public ResponseEntity<ApiResponse<String>> deleteMyAccount(@AuthenticationPrincipal UserDetails ud,
                                                               HttpServletRequest req, HttpServletResponse res) {
        UUID userId = UUID.fromString(ud.getUsername());
        userService.deleteUserById(userId); // soft delete
        authService.revokeAllSessions(userId); // every device, not just this one
        authService.logoutService(req, res);

        return ResponseEntity
                .ok(ApiResponse.<String>builder().success(true).message("Account deleted").data(null).build());
    }

}
