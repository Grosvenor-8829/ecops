package com.ecops.controller.admin;

import com.ecops.common.result.Result;
import com.ecops.dto.MenuVO;
import com.ecops.dto.RoleVO;
import com.ecops.dto.UserVO;
import com.ecops.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 后台最小 RBAC 只读管理接口：用户/角色/菜单列表。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminRbacController {

    private final AuthService authService;

    public AdminRbacController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/users")
    public Result<List<UserVO>> users() {
        return Result.success(authService.listUsers());
    }

    @GetMapping("/roles")
    public Result<List<RoleVO>> roles() {
        return Result.success(authService.listRoles());
    }

    @GetMapping("/menus")
    public Result<List<MenuVO>> menus() {
        return Result.success(authService.listMenus());
    }
}
