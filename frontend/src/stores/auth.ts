import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { TOKEN_STORAGE_KEY } from '../api/request'
import {
  getMe,
  getMyMenus,
  login as loginApi,
  register as registerApi,
} from '../api/auth'
import type { AuthUser, LoginRequest, LoginVO, MenuVO, RegisterRequest } from '../api/auth'

/**
 * 认证状态：Pinia 保存 token、当前用户与角色菜单；token 同步持久化到 localStorage，
 * 供 Axios 请求拦截器读取并写入 satoken header。
 */
export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_STORAGE_KEY) || '')
  const user = ref<AuthUser | null>(null)
  const menus = ref<MenuVO[]>([])
  const initialized = ref(false)
  let loadingPromise: Promise<void> | null = null

  const isLoggedIn = computed(() => Boolean(token.value && user.value))
  const roleCode = computed(() => user.value?.roleCode ?? '')
  const isAdmin = computed(() => roleCode.value === 'ADMIN')
  const isStaff = computed(() => roleCode.value === 'ADMIN' || roleCode.value === 'OPERATOR')
  const homePath = computed(() => (isStaff.value ? '/admin' : '/portal'))

  function setToken(value: string) {
    token.value = value
    if (value) {
      localStorage.setItem(TOKEN_STORAGE_KEY, value)
    } else {
      localStorage.removeItem(TOKEN_STORAGE_KEY)
    }
  }

  function clearAuth() {
    setToken('')
    user.value = null
    menus.value = []
    initialized.value = false
    loadingPromise = null
  }

  /**
   * 页面刷新后用已有 token 恢复用户信息与角色菜单；失败则清空登录态。
   */
  async function ensureLoaded() {
    if (!token.value) {
      initialized.value = true
      return
    }
    if (initialized.value && user.value) {
      return
    }
    if (loadingPromise) {
      return loadingPromise
    }
    loadingPromise = (async () => {
      try {
        user.value = await getMe()
        menus.value = await getMyMenus()
        initialized.value = true
      } catch {
        clearAuth()
      } finally {
        loadingPromise = null
      }
    })()
    return loadingPromise
  }

  async function login(payload: LoginRequest): Promise<LoginVO> {
    const result = await loginApi(payload)
    setToken(result.tokenValue)
    initialized.value = false
    user.value = {
      id: result.userId,
      username: result.username,
      nickname: result.nickname,
      phone: null,
      email: null,
      roleId: null,
      roleCode: result.roleCode,
      roleName: result.roleName,
      isEnabled: 1,
      createdAt: '',
      updatedAt: '',
    }
    await ensureLoaded()
    return result
  }

  async function register(payload: RegisterRequest): Promise<number> {
    return registerApi(payload)
  }

  async function fetchMenus(): Promise<MenuVO[]> {
    if (!token.value) {
      menus.value = []
      return []
    }
    menus.value = await getMyMenus()
    return menus.value
  }

  function logout() {
    clearAuth()
  }

  return {
    token,
    user,
    menus,
    initialized,
    isLoggedIn,
    roleCode,
    isAdmin,
    isStaff,
    homePath,
    ensureLoaded,
    login,
    register,
    fetchMenus,
    logout,
  }
})
