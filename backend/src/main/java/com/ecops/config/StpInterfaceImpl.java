package com.ecops.config;

import cn.dev33.satoken.stp.StpInterface;
import com.ecops.entity.SysRole;
import com.ecops.entity.SysUser;
import com.ecops.mapper.SysMenuMapper;
import com.ecops.mapper.SysRoleMapper;
import com.ecops.mapper.SysUserMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sa-Token 角色与权限数据源：基于 sys_user.role_id + sys_role + sys_role_menu + sys_menu。
 */
@Component
public class StpInterfaceImpl implements StpInterface {

    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysMenuMapper sysMenuMapper;

    public StpInterfaceImpl(SysUserMapper sysUserMapper,
                            SysRoleMapper sysRoleMapper,
                            SysMenuMapper sysMenuMapper) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysMenuMapper = sysMenuMapper;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        SysUser user = findEnabledUser(loginId);
        if (user == null || user.getRoleId() == null) {
            return List.of();
        }
        SysRole role = findEnabledRole(user.getRoleId());
        if (role == null) {
            return List.of();
        }
        List<String> permissions = sysMenuMapper.selectPermissionsByRoleId(role.getId());
        if (permissions == null || permissions.isEmpty()) {
            return List.of();
        }
        return permissions.stream()
                .filter(permission -> permission != null && !permission.isBlank())
                .distinct()
                .toList();
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        SysUser user = findEnabledUser(loginId);
        if (user == null || user.getRoleId() == null) {
            return List.of();
        }
        SysRole role = findEnabledRole(user.getRoleId());
        if (role == null || role.getRoleCode() == null || role.getRoleCode().isBlank()) {
            return List.of();
        }
        return List.of(role.getRoleCode());
    }

    private SysUser findEnabledUser(Object loginId) {
        if (loginId == null) {
            return null;
        }
        Long userId;
        try {
            userId = Long.valueOf(String.valueOf(loginId));
        } catch (NumberFormatException e) {
            return null;
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null
                || Integer.valueOf(1).equals(user.getIsDeleted())
                || !Integer.valueOf(1).equals(user.getIsEnabled())) {
            return null;
        }
        return user;
    }

    private SysRole findEnabledRole(Long roleId) {
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null
                || Integer.valueOf(1).equals(role.getIsDeleted())
                || !Integer.valueOf(1).equals(role.getIsEnabled())) {
            return null;
        }
        return role;
    }
}
