package com.ecops.controller;

import com.ecops.common.result.Result;
import com.ecops.dto.LoginRequest;
import com.ecops.dto.LoginVO;
import com.ecops.dto.MenuVO;
import com.ecops.dto.RegisterRequest;
import com.ecops.dto.UserVO;
import com.ecops.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 认证接口：登录/注册（白名单），当前用户/菜单（需登录）。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(authService.login(request));
    }

    @PostMapping("/register")
    public Result<Long> register(@RequestBody RegisterRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(authService.register(request));
    }

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.success(authService.currentUser());
    }

    @GetMapping("/menus")
    public Result<List<MenuVO>> menus() {
        return Result.success(authService.currentUserMenus());
    }
}
