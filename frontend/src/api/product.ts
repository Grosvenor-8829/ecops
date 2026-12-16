import { request } from './request'
import type { PageResult } from './request'

/** 分类视图对象 */
export interface CategoryVO {
  id: number
  parentId: number
  name: string
  sort: number
  status: number
  createdAt: string
  updatedAt: string
}

/** 分类新增/编辑请求体 */
export interface CategoryPayload {
  parentId?: number
  name: string
  sort?: number
  status?: number
}

/** SPU 视图对象 */
export interface SpuVO {
  id: number
  categoryId: number
  categoryName: string | null
  spuName: string
  subtitle: string | null
  description: string | null
  status: number
  coverPlaceholder: string | null
  createdAt: string
  updatedAt: string
}

/** SPU 分页查询参数 */
export interface SpuQuery {
  pageNum: number
  pageSize: number
  keyword?: string
  categoryId?: number
  status?: number
}

/** SPU 新增/编辑请求体 */
export interface SpuPayload {
  categoryId: number
  spuName: string
  subtitle?: string
  description?: string
  status?: number
  coverPlaceholder?: string
}

/** SKU 规格属性 */
export interface SkuSpecAttr {
  name: string
  value: string
}

/** SKU 视图对象 */
export interface SkuVO {
  id: number
  spuId: number
  spuName: string | null
  skuCode: string
  skuName: string
  specName: string | null
  specAttrs: SkuSpecAttr[] | null
  price: number
  status: number
  createdAt: string
  updatedAt: string
}

/** SKU 分页查询参数 */
export interface SkuQuery {
  pageNum: number
  pageSize: number
  spuId?: number
}

/** SKU 新增/编辑请求体 */
export interface SkuPayload {
  spuId: number
  skuCode: string
  skuName: string
  specName?: string
  specAttrs?: SkuSpecAttr[]
  price: number
  status?: number
}

// ---------------- 分类 ----------------

export function listCategories(): Promise<CategoryVO[]> {
  return request<CategoryVO[]>({
    url: '/admin/categories',
    method: 'get',
  })
}

export function createCategory(payload: CategoryPayload): Promise<number> {
  return request<number>({
    url: '/admin/categories',
    method: 'post',
    data: payload,
  })
}

export function updateCategory(id: number, payload: CategoryPayload): Promise<void> {
  return request<void>({
    url: `/admin/categories/${id}`,
    method: 'put',
    data: payload,
  })
}

export function deleteCategory(id: number): Promise<void> {
  return request<void>({
    url: `/admin/categories/${id}`,
    method: 'delete',
  })
}

// ---------------- SPU ----------------

export function pageSpus(params: SpuQuery): Promise<PageResult<SpuVO>> {
  return request<PageResult<SpuVO>>({
    url: '/admin/spus',
    method: 'get',
    params,
  })
}

export function createSpu(payload: SpuPayload): Promise<number> {
  return request<number>({
    url: '/admin/spus',
    method: 'post',
    data: payload,
  })
}

export function updateSpu(id: number, payload: SpuPayload): Promise<void> {
  return request<void>({
    url: `/admin/spus/${id}`,
    method: 'put',
    data: payload,
  })
}

export function updateSpuStatus(id: number, status: number): Promise<void> {
  return request<void>({
    url: `/admin/spus/${id}/status`,
    method: 'put',
    data: { status },
  })
}

export function deleteSpu(id: number): Promise<void> {
  return request<void>({
    url: `/admin/spus/${id}`,
    method: 'delete',
  })
}

// ---------------- SKU ----------------

export function pageSkus(params: SkuQuery): Promise<PageResult<SkuVO>> {
  return request<PageResult<SkuVO>>({
    url: '/admin/skus',
    method: 'get',
    params,
  })
}

export function createSku(payload: SkuPayload): Promise<number> {
  return request<number>({
    url: '/admin/skus',
    method: 'post',
    data: payload,
  })
}

export function updateSku(id: number, payload: SkuPayload): Promise<void> {
  return request<void>({
    url: `/admin/skus/${id}`,
    method: 'put',
    data: payload,
  })
}

export function updateSkuStatus(id: number, status: number): Promise<void> {
  return request<void>({
    url: `/admin/skus/${id}/status`,
    method: 'put',
    data: { status },
  })
}

export function deleteSku(id: number): Promise<void> {
  return request<void>({
    url: `/admin/skus/${id}`,
    method: 'delete',
  })
}
