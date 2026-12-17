import request from '@/utils/request';

export interface InventoryStock {
  id: string | number;
  warehouseId: string | number;
  warehouseCode: string;
  warehouseName: string;
  productId: string | number;
  productName: string;
  skuId: string | number;
  skuCode: string;
  skuName: string;
  specText: string;
  onHandQty: number;
  reservedQty: number;
  availableQty: number;
  safetyStock: number;
  lowStock: boolean;
  balanceVersion: number;
  updateTime: string;
}

export interface StockLedger {
  id: string | number;
  inventoryId: string | number;
  warehouseId: string | number;
  warehouseName: string;
  skuId: string | number;
  skuCode: string;
  skuName: string;
  balanceVersion: number;
  actionType: string;
  sourceOrderType: string;
  sourceOrderId: string | number;
  sourceOrderNo: string;
  sourceDocNo?: string;
  onHandBefore: number;
  onHandDelta: number;
  onHandAfter: number;
  reservedBefore: number;
  reservedDelta: number;
  reservedAfter: number;
  operatorName: string;
  requestKey?: string;
  occurredAt: string;
}

export const pageInventoryStocks = (params: any) =>
  request({ url: '/cangxu/inventory/stocks', method: 'get', params });

export const listProductStocks = (productId: string | number) =>
  request({ url: `/cangxu/inventory/stocks/by-product/${productId}`, method: 'get' });

export interface StockAvailableSummary {
  skuId: string | number;
  onHandQty: number;
  reservedQty: number;
  availableQty: number;
}

export const batchAvailableStocks = (params: { warehouseId: string | number; skuIds: string }) =>
  request({ url: '/cangxu/inventory/stocks/batch-available', method: 'get', params });

export const pageStockLedgers = (params: any) =>
  request({ url: '/cangxu/inventory/ledgers', method: 'get', params });

export const pageStockReservations = (params: any) =>
  request({ url: '/cangxu/inventory/reservations', method: 'get', params });
