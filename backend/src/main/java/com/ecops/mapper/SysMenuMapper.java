package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.SysMenu;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 系统菜单/权限 Mapper。
 */
public interface SysMenuMapper extends BaseMapper<SysMenu> {

    /**
     * 查询角色可访问的菜单（目录/菜单，启用且可见），按排序值升序。
     */
    @Select("""
            SELECT DISTINCT m.*
              FROM sys_menu m
              JOIN sys_role_menu rm ON rm.menu_id = m.id
             WHERE rm.role_id = #{roleId}
               AND m.is_deleted = 0
               AND m.is_enabled = 1
               AND m.is_visible = 1
               AND m.menu_type IN (1, 2)
             ORDER BY m.sort_order ASC, m.id ASC
            """)
    List<SysMenu> selectMenusByRoleId(@Param("roleId") Long roleId);

    /**
     * 查询角色拥有的按钮/菜单权限标识。
     */
    @Select("""
            SELECT DISTINCT m.permission
              FROM sys_menu m
              JOIN sys_role_menu rm ON rm.menu_id = m.id
             WHERE rm.role_id = #{roleId}
               AND m.is_deleted = 0
               AND m.is_enabled = 1
               AND m.permission IS NOT NULL
               AND m.permission <> ''
            """)
    List<String> selectPermissionsByRoleId(@Param("roleId") Long roleId);
}
