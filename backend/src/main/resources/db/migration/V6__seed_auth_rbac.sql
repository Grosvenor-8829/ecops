-- =====================================================================
-- ECops 切片8/1：认证与 RBAC 演示数据
-- V6__seed_auth_rbac.sql
--
-- 说明：
--   1. 复用 V1 的 sys_role / sys_user / sys_menu / sys_role_menu，不新建用户表。
--   2. 演示账号（BCrypt 密码均为 123456）：
--        admin    / 123456 -> ADMIN
--        operator / 123456 -> OPERATOR
--        user     / 123456 -> USER（user id=1，与演示订单 user_id=1 对齐）
--   3. 菜单对应后台最终菜单：工作台、商品、分类、库存、订单、异常、Agent任务、
--      审批中心、回放、用户权限、消息管理（含按钮级权限示例）。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 角色 3 条
-- ---------------------------------------------------------------------
INSERT INTO sys_role (id, role_code, role_name, description, is_enabled) VALUES
(1, 'ADMIN', '管理员', '系统管理员：全部菜单与用户权限管理', 1),
(2, 'OPERATOR', '运营人员', '运营人员：工作台、商品、分类、库存、订单、异常、Agent、审批、回放', 1),
(3, 'USER', '普通用户', '前台购物用户', 1);

-- ---------------------------------------------------------------------
-- 演示用户 3 条（密码统一为 123456 的 BCrypt 哈希）
-- ---------------------------------------------------------------------
INSERT INTO sys_user (id, username, password, nickname, phone, email, role_id, is_enabled) VALUES
(1, 'user', '$2a$10$7JSZ3tIXsXuyFDW2mHoDFekrXEuYiyY0HUB/HgSVfKGdvHShp76AO', '演示用户', '13800138000', 'user@ecops.demo', 3, 1),
(2, 'admin', '$2a$10$7JSZ3tIXsXuyFDW2mHoDFekrXEuYiyY0HUB/HgSVfKGdvHShp76AO', '系统管理员', '13800000001', 'admin@ecops.demo', 1, 1),
(3, 'operator', '$2a$10$7JSZ3tIXsXuyFDW2mHoDFekrXEuYiyY0HUB/HgSVfKGdvHShp76AO', '运营人员', '13800000002', 'operator@ecops.demo', 2, 1);

-- ---------------------------------------------------------------------
-- 后台菜单 11 条 + 用户权限按钮 3 条
-- ---------------------------------------------------------------------
INSERT INTO sys_menu
(id, parent_id, menu_name, menu_type, path, component, permission, icon, sort_order, is_visible, is_enabled)
VALUES
(1, 0, '工作台', 2, '/admin', 'views/admin/Workbench', 'admin:dashboard', 'Odometer', 1, 1, 1),
(2, 0, '商品管理', 2, '/admin/products', 'views/admin/ProductList', 'admin:product:list', 'Goods', 2, 1, 1),
(3, 0, '分类管理', 2, '/admin/categories', 'views/admin/CategoryList', 'admin:category:list', 'Menu', 3, 1, 1),
(4, 0, '库存管理', 2, '/admin/stocks', 'views/admin/StockList', 'admin:stock:list', 'Box', 4, 1, 1),
(5, 0, '订单管理', 2, '/admin/orders', 'views/admin/OrderList', 'admin:order:list', 'Tickets', 5, 1, 1),
(6, 0, '异常订单', 2, '/admin/anomalies', 'views/admin/AnomalyList', 'admin:anomaly:list', 'Warning', 6, 1, 1),
(7, 0, 'Agent 任务', 2, '/admin/tasks', 'views/agent/TaskList', 'admin:agent:task:list', 'Cpu', 7, 1, 1),
(8, 0, '审批中心', 2, '/admin/approvals', 'views/agent/ApprovalCenter', 'admin:approval:list', 'Finished', 8, 1, 1),
(9, 0, '回放', 2, '/admin/replay', 'views/agent/TaskTimeline', 'admin:replay:view', 'VideoPlay', 9, 1, 1),
(10, 0, '用户权限', 2, '/admin/users', 'views/admin/UserList', 'admin:user:list', 'User', 10, 1, 1),
(11, 10, '新增用户', 3, NULL, NULL, 'admin:user:add', NULL, 1, 1, 1),
(12, 10, '编辑用户', 3, NULL, NULL, 'admin:user:edit', NULL, 2, 1, 1),
(13, 10, '删除用户', 3, NULL, NULL, 'admin:user:delete', NULL, 3, 1, 1),
(14, 0, '消息管理', 2, '/admin/messages', 'views/admin/MessageManage', 'admin:message:send', 'Bell', 11, 1, 1);

-- ---------------------------------------------------------------------
-- 角色菜单关联：ADMIN 全部，OPERATOR 排除用户权限但含消息管理，USER 无后台菜单
-- ---------------------------------------------------------------------
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7), (1, 8), (1, 9), (1, 10),
(1, 11), (1, 12), (1, 13), (1, 14),
(2, 1), (2, 2), (2, 3), (2, 4), (2, 5), (2, 6), (2, 7), (2, 8), (2, 9), (2, 14);
