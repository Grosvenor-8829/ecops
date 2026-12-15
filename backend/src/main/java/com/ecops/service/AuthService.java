package com.ecops.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecops.common.exception.UnauthorizedException;
import com.ecops.dto.LoginRequest;
import com.ecops.dto.LoginVO;
import com.ecops.dto.MenuVO;
import com.ecops.dto.RegisterRequest;
import com.ecops.dto.RoleVO;
import com.ecops.dto.UserVO;
import com.ecops.entity.SysMenu;
import com.ecops.entity.SysRole;
import com.ecops.entity.SysUser;
import com.ecops.mapper.SysMenuMapper;
import com.ecops.mapper.SysRoleMapper;
import com.ecops.mapper.SysUserMapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 认证与 RBAC 最小服务：登录、注册、当前用户、角色菜单与后台只读查询。
 */
@Service
public class AuthService {

    private static final int ENABLED = 1;
    private static final int USERNAME_MIN_LENGTH = 3;
    private static final int USERNAME_MAX_LENGTH = 50;
    private static final int PASSWORD_MIN_LENGTH = 6;
    private static final int PASSWORD_MAX_LENGTH = 64;

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysMenuMapper sysMenuMapper;
    private final BCryptPasswordEncoder passwordEncoder;

    public AuthService(SysUserMapper sysUserMapper,
                       SysRoleMapper sysRoleMapper,
                       SysMenuMapper sysMenuMapper,
                       BCryptPasswordEncoder passwordEncoder) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysMenuMapper = sysMenuMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 登录：校验用户名/BCrypt 密码后签发 Sa-Token（header 名 satoken）。
     */
    public LoginVO login(LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        String password = request.getPassword();
        if (username.isEmpty() || password == null || password.isEmpty()) {
            throw new IllegalArgumentException("用户名和密码不能为空");
        }
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .eq(SysUser::getIsDeleted, 0));
        if (user == null || user.getPassword() == null
                || !passwordEncoder.matches(password, user.getPassword())) {
            throw new UnauthorizedException("用户名或密码错误");
        }
        if (!Integer.valueOf(ENABLED).equals(user.getIsEnabled())) {
            throw new UnauthorizedException("账号已禁用");
        }
        SysRole role = requireRole(user.getRoleId());
        StpUtil.login(user.getId());
        String tokenName = StpUtil.getTokenInfo().getTokenName();
        String tokenValue = StpUtil.getTokenValue();

        LoginVO vo = new LoginVO();
        vo.setTokenName(tokenName);
        vo.setTokenValue(tokenValue);
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        if (role != null) {
            vo.setRoleCode(role.getRoleCode());
            vo.setRoleName(role.getRoleName());
        }
        return vo;
    }

    /**
     * 注册：共用 sys_user，默认角色 USER，密码 BCrypt 存储。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long register(RegisterRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        if (username.isEmpty()) {
            throw new IllegalArgumentException("用户名不能为空");
        }
        if (username.length() < USERNAME_MIN_LENGTH || username.length() > USERNAME_MAX_LENGTH) {
            throw new IllegalArgumentException("用户名长度需在 " + USERNAME_MIN_LENGTH
                    + "~" + USERNAME_MAX_LENGTH + " 之间");
        }
        String password = request.getPassword();
        if (password == null || password.length() < PASSWORD_MIN_LENGTH
                || password.length() > PASSWORD_MAX_LENGTH) {
            throw new IllegalArgumentException("密码长度需在 " + PASSWORD_MIN_LENGTH
                    + "~" + PASSWORD_MAX_LENGTH + " 之间");
        }
        String nickname = request.getNickname() == null ? "" : request.getNickname().trim();
        if (nickname.isEmpty()) {
            nickname = username;
        }
        if (nickname.length() > 50) {
            throw new IllegalArgumentException("昵称长度不能超过 50");
        }
        String phone = trimToNull(request.getPhone());
        if (phone != null && phone.length() > 20) {
            throw new IllegalArgumentException("手机号长度不能超过 20");
        }
        String email = trimToNull(request.getEmail());
        if (email != null && email.length() > 100) {
            throw new IllegalArgumentException("邮箱长度不能超过 100");
        }

        // uk_sys_user_username 覆盖软删除数据，查重不限定 is_deleted
        Long count = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (count != null && count > 0) {
            throw new IllegalArgumentException("用户名已存在");
        }
        SysRole userRole = sysRoleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, SysRole.ROLE_USER)
                .eq(SysRole::getIsDeleted, 0));
        if (userRole == null || !Integer.valueOf(ENABLED).equals(userRole.getIsEnabled())) {
            throw new IllegalStateException("默认角色 USER 不存在或已禁用");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(nickname);
        user.setPhone(phone);
        user.setEmail(email);
        user.setRoleId(userRole.getId());
        user.setIsEnabled(ENABLED);
        user.setIsDeleted(0);
        sysUserMapper.insert(user);
        return user.getId();
    }

    /**
     * 当前登录用户信息。
     */
    public UserVO currentUser() {
        SysUser user = requireCurrentUser();
        SysRole role = requireRole(user.getRoleId());
        return toUserVO(user, role);
    }

    /**
     * 当前登录用户角色可访问的菜单（目录/菜单，启用且可见）。
     */
    public List<MenuVO> currentUserMenus() {
        SysUser user = requireCurrentUser();
        if (user.getRoleId() == null) {
            return List.of();
        }
        List<SysMenu> menus = sysMenuMapper.selectMenusByRoleId(user.getRoleId());
        if (menus == null || menus.isEmpty()) {
            return List.of();
        }
        return menus.stream().map(this::toMenuVO).toList();
    }

    /**
     * 后台最小用户列表（不暴露密码）。
     */
    public List<UserVO> listUsers() {
        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getIsDeleted, 0)
                .orderByAsc(SysUser::getId));
        if (users == null || users.isEmpty()) {
            return List.of();
        }
        Set<Long> roleIds = new HashSet<>();
        for (SysUser user : users) {
            if (user.getRoleId() != null) {
                roleIds.add(user.getRoleId());
            }
        }
        Map<Long, SysRole> roleMap = new HashMap<>();
        if (!roleIds.isEmpty()) {
            for (SysRole role : sysRoleMapper.selectBatchIds(roleIds)) {
                roleMap.put(role.getId(), role);
            }
        }
        List<UserVO> result = new ArrayList<>(users.size());
        for (SysUser user : users) {
            result.add(toUserVO(user, roleMap.get(user.getRoleId())));
        }
        return result;
    }

    /**
     * 后台最小角色列表。
     */
    public List<RoleVO> listRoles() {
        List<SysRole> roles = sysRoleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getIsDeleted, 0)
                .orderByAsc(SysRole::getId));
        if (roles == null || roles.isEmpty()) {
            return List.of();
        }
        return roles.stream().map(this::toRoleVO).toList();
    }

    /**
     * 后台最小菜单/权限列表（含目录、菜单、按钮）。
     */
    public List<MenuVO> listMenus() {
        List<SysMenu> menus = sysMenuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getIsDeleted, 0)
                .orderByAsc(SysMenu::getSortOrder)
                .orderByAsc(SysMenu::getId));
        if (menus == null || menus.isEmpty()) {
            return List.of();
        }
        return menus.stream().map(this::toMenuVO).toList();
    }

    private SysUser requireCurrentUser() {
        long userId;
        try {
            userId = StpUtil.getLoginIdAsLong();
        } catch (Exception e) {
            throw new UnauthorizedException("未登录或登录已过期");
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getIsDeleted())
                || !Integer.valueOf(ENABLED).equals(user.getIsEnabled())) {
            try {
                StpUtil.logout();
            } catch (Exception ignored) {
                // 无上下文时忽略登出失败
            }
            throw new UnauthorizedException("用户不存在或已禁用");
        }
        return user;
    }

    private SysRole requireRole(Long roleId) {
        if (roleId == null) {
            return null;
        }
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null || Integer.valueOf(1).equals(role.getIsDeleted())
                || !Integer.valueOf(ENABLED).equals(role.getIsEnabled())) {
            return null;
        }
        return role;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private UserVO toUserVO(SysUser user, SysRole role) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setPhone(user.getPhone());
        vo.setEmail(user.getEmail());
        vo.setRoleId(user.getRoleId());
        if (role != null) {
            vo.setRoleCode(role.getRoleCode());
            vo.setRoleName(role.getRoleName());
        }
        vo.setIsEnabled(user.getIsEnabled());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setUpdatedAt(user.getUpdatedAt());
        return vo;
    }

    private RoleVO toRoleVO(SysRole role) {
        RoleVO vo = new RoleVO();
        vo.setId(role.getId());
        vo.setRoleCode(role.getRoleCode());
        vo.setRoleName(role.getRoleName());
        vo.setDescription(role.getDescription());
        vo.setIsEnabled(role.getIsEnabled());
        vo.setCreatedAt(role.getCreatedAt());
        vo.setUpdatedAt(role.getUpdatedAt());
        return vo;
    }

    private MenuVO toMenuVO(SysMenu menu) {
        MenuVO vo = new MenuVO();
        vo.setId(menu.getId());
        vo.setParentId(menu.getParentId());
        vo.setMenuName(menu.getMenuName());
        vo.setMenuType(menu.getMenuType());
        vo.setPath(menu.getPath());
        vo.setComponent(menu.getComponent());
        vo.setPermission(menu.getPermission());
        vo.setIcon(menu.getIcon());
        vo.setSortOrder(menu.getSortOrder());
        vo.setIsVisible(menu.getIsVisible());
        vo.setIsEnabled(menu.getIsEnabled());
        vo.setCreatedAt(menu.getCreatedAt());
        vo.setUpdatedAt(menu.getUpdatedAt());
        return vo;
    }
}
