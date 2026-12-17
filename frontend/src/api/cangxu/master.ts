import request from '@/utils/request';

export interface CxCategory {
  id?: string | number;
  code: string;
  name: string;
  parentId?: string | number;
  sortOrder?: number;
  status: string;
  remark?: string;
}

export interface CxSku {
  id?: string | number;
  productId?: string | number;
  productCode?: string;
  productName?: string;
  skuCode: string;
  skuName: string;
  specText?: string;
  purchasePrice?: number | null;
  salePrice: number;
  safetyStock: number;
  status: string;
}

export interface CxProduct {
  id?: string | number;
  code: string;
  name: string;
  categoryId?: string | number;
  categoryName?: string;
  brand?: string;
  unit?: string;
  status: string;
  remark?: string;
  skus: CxSku[];
}

export interface CxWarehouse {
  id?: string | number;
  code: string;
  name: string;
  address?: string;
  contact?: string;
  phone?: string;
  status: string;
  remark?: string;
}

export interface UserWarehouseAuth {
  userId: string | number;
  userName: string;
  nickName: string;
  status: string;
  warehouseIds: (string | number)[];
  warehouseNames: string[];
}

export interface PartyOption {
  id: string | number;
  code: string;
  name: string;
}

export interface CxParty {
  id?: string | number;
  code: string;
  name: string;
  contact?: string;
  phone?: string;
  address?: string;
  status: string;
  remark?: string;
}

// 分类
export const listCategories = (params?: { keyword?: string; status?: string }) =>
  request({ url: '/cangxu/categories', method: 'get', params });

export const createCategory = (data: CxCategory) =>
  request({ url: '/cangxu/categories', method: 'post', data });

export const updateCategory = (id: string | number, data: CxCategory) =>
  request({ url: `/cangxu/categories/${id}`, method: 'put', data });

export const changeCategoryStatus = (id: string | number, status: string) =>
  request({ url: `/cangxu/categories/${id}/status`, method: 'put', params: { status } });

// 商品与 SKU
export const pageProducts = (params: any) =>
  request({ url: '/cangxu/products', method: 'get', params });

export const getProductDetail = (id: string | number) =>
  request({ url: `/cangxu/products/${id}`, method: 'get' });

export const createProduct = (data: CxProduct) =>
  request({ url: '/cangxu/products', method: 'post', data });

export const updateProduct = (id: string | number, data: CxProduct) =>
  request({ url: `/cangxu/products/${id}`, method: 'put', data });

export const changeProductStatus = (id: string | number, status: string) =>
  request({ url: `/cangxu/products/${id}/status`, method: 'put', params: { status } });

export const searchSkus = (params?: { keyword?: string; status?: string; pageNum?: number; pageSize?: number; ids?: string }) =>
  request({ url: '/cangxu/skus', method: 'get', params });

// 仓库
export const listWarehouses = (params?: { keyword?: string; status?: string }) =>
  request({ url: '/cangxu/warehouses', method: 'get', params });

export const getWarehouseDetail = (id: string | number) =>
  request({ url: `/cangxu/warehouses/${id}`, method: 'get' });

export const createWarehouse = (data: CxWarehouse) =>
  request({ url: '/cangxu/warehouses', method: 'post', data });

export const updateWarehouse = (id: string | number, data: CxWarehouse) =>
  request({ url: `/cangxu/warehouses/${id}`, method: 'put', data });

export const changeWarehouseStatus = (id: string | number, status: string) =>
  request({ url: `/cangxu/warehouses/${id}/status`, method: 'put', params: { status } });

// 仓库授权
export const listWarehouseAuths = () =>
  request({ url: '/cangxu/warehouse-auth', method: 'get' });

export const saveWarehouseAuths = (data: { userId: string | number; warehouseIds: (string | number)[] }) =>
  request({ url: '/cangxu/warehouse-auth', method: 'put', data });

// 供应商
export const pageSuppliers = (params: any) =>
  request({ url: '/cangxu/suppliers', method: 'get', params });

export const listSupplierOptions = () =>
  request({ url: '/cangxu/suppliers/options', method: 'get', params: { status: '0' } });

export const createSupplier = (data: CxParty) =>
  request({ url: '/cangxu/suppliers', method: 'post', data });

export const updateSupplier = (id: string | number, data: CxParty) =>
  request({ url: `/cangxu/suppliers/${id}`, method: 'put', data });

export const changeSupplierStatus = (id: string | number, status: string) =>
  request({ url: `/cangxu/suppliers/${id}/status`, method: 'put', params: { status } });

// 客户
export const pageCustomers = (params: any) =>
  request({ url: '/cangxu/customers', method: 'get', params });

export const listCustomerOptions = () =>
  request({ url: '/cangxu/customers/options', method: 'get', params: { status: '0' } });

export const createCustomer = (data: CxParty) =>
  request({ url: '/cangxu/customers', method: 'post', data });

export const updateCustomer = (id: string | number, data: CxParty) =>
  request({ url: `/cangxu/customers/${id}`, method: 'put', data });

export const changeCustomerStatus = (id: string | number, status: string) =>
  request({ url: `/cangxu/customers/${id}/status`, method: 'put', params: { status } });
