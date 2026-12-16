import { request } from './request'

/** 登录请求体 */
export interface LoginRequest {
  username: string
  password: string
}

/** 注册请求体 */
export interface RegisterRequest {
  username: string
  password: string
  nickname?: string
  phone?: string
  email?: string
}

/** 登录成功返回 */
export interface LoginVO {
  tokenName: string
  tokenValue: string
  userId: number
  username: string
  nickname: string | null
  roleCode: string
  roleName: string | null
}

/** 当前用户 / 后台用户列表视图对象 */
export interface AuthUser {
  id: number
  username: string
  nickname: string | null
  phone: string | null
  email: string | null
  roleId: number | null
  roleCode: string | null
  roleName: string | null
  isEnabled: number
  createdAt: string
  updatedAt: string
}

/** 角色视图对象 */
export interface RoleVO {
  id: number
  roleCode: string
  roleName: string
  description: string | null
  isEnabled: number
  createdAt: string
  updatedAt: string
}

/** 菜单/权限视图对象 */
export interface MenuVO {
  id: number
  parentId: number
  menuName: string
  /** 1目录 2菜单 3按钮 */
  menuType: number
  path: string | null
  component: string | null
  permission: string | null
  icon: string | null
  sortOrder: number
  isVisible: number
  isEnabled: number
  createdAt: string
  updatedAt: string
}

export function login(payload: LoginRequest): Promise<LoginVO> {
  return request<LoginVO>({
    url: '/auth/login',
    method: 'post',
    data: payload,
  })
}

export function register(payload: RegisterRequest): Promise<number> {
  return request<number>({
    url: '/auth/register',
    method: 'post',
    data: payload,
  })
}

export function getMe(): Promise<AuthUser> {
  return request<AuthUser>({
    url: '/auth/me',
    method: 'get',
  })
}

export function getMyMenus(): Promise<MenuVO[]> {
  return request<MenuVO[]>({
    url: '/auth/menus',
    method: 'get',
  })
}

export function listAdminUsers(): Promise<AuthUser[]> {
  return request<AuthUser[]>({
    url: '/admin/users',
    method: 'get',
  })
}

export function listAdminRoles(): Promise<RoleVO[]> {
  return request<RoleVO[]>({
    url: '/admin/roles',
    method: 'get',
  })
}

export function listAdminMenus(): Promise<MenuVO[]> {
  return request<MenuVO[]>({
    url: '/admin/menus',
    method: 'get',
  })
}
