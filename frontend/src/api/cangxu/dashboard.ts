import request from '@/utils/request';

export interface DashboardOverview {
  purchaseInAmount?: number | null;
  salesOutAmount: number;
  totalOnHandQty: number;
  totalReservedQty: number;
  totalAvailableQty: number;
  lowStockCount: number;
  pendingPurchaseApprovalCount: number;
  pendingSalesApprovalCount: number;
  pendingPurchaseReceiptCount: number;
  pendingSalesDeliveryCount: number;
  trendDates: string[];
  purchaseTrendAmounts?: number[] | null;
  salesTrendAmounts: number[];
  todoItems: any[];
  lowStockItems: any[];
}

export interface ReconcileReport {
  checkedAt: string;
  warehouseScope: string;
  totalInventoryRows: number;
  matchedRows: number;
  discrepancyRows: number;
  balanced: boolean;
  totalOnHandQty: number;
  totalReservedQty: number;
  discrepancies: any[];
}

export const getDashboardOverview = (params?: { warehouseId?: any; startDate?: string; endDate?: string }) =>
  request({ url: '/cangxu/dashboard/overview', method: 'get', params });

export const runInventoryReconcile = (warehouseId?: any) =>
  request({ url: '/cangxu/inventory/reconcile/run', method: 'post', params: { warehouseId } });

export const getInventoryReconcile = (warehouseId?: any) =>
  request({ url: '/cangxu/inventory/reconcile', method: 'get', params: { warehouseId } });
