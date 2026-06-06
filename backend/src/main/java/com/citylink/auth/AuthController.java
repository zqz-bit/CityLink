package com.citylink.auth;

import com.citylink.common.ApiResponse;
import com.citylink.model.Dto;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/otp/send")
    public ApiResponse<Map<String, Object>> send(@RequestBody Dto.OtpSendRequest request) {
        return ApiResponse.ok(authService.sendOtp(request.phone()));
    }

    @PostMapping("/otp/login")
    public ApiResponse<Dto.LoginResponse> login(@RequestBody Dto.OtpLoginRequest request) {
        return ApiResponse.ok(authService.login(request.phone(), request.code()));
    }
}
