import request from '@/utils/request';

export interface PurchaseOrderItem {
  id?: string | number;
  lineNo?: number;
  skuId: string | number;
  skuCode?: string;
  skuName?: string;
  specText?: string;
  qty: number;
  unitPrice: number;
  lineAmount?: number;
}

export interface PurchaseReceipt {
  id: string | number;
  receiptNo: string;
  purchaseOrderId: string | number;
  purchaseOrderNo: string;
  warehouseId: string | number;
  warehouseName?: string;
  supplierId: string | number;
  supplierName?: string;
  totalQty: number;
  totalAmount: number;
  operatorName: string;
  receiveTime: string;
  items?: PurchaseOrderItem[];
}

export interface PurchaseOrder {
  id?: string | number;
  orderNo?: string;
  warehouseId?: string | number;
  warehouseName?: string;
  supplierId?: string | number;
  supplierName?: string;
  status?: string;
  totalQty?: number;
  totalAmount?: number;
  remark?: string;
  rejectReason?: string;
  submitTime?: string;
  approveTime?: string;
  receiveTime?: string;
  cancelTime?: string;
  createTime?: string;
  items: PurchaseOrderItem[];
  receipt?: PurchaseReceipt;
}

export const pagePurchaseOrders = (params: any) =>
  request({ url: '/cangxu/purchase-orders', method: 'get', params });

export const getPurchaseOrderDetail = (id: string | number) =>
  request({ url: `/cangxu/purchase-orders/${id}`, method: 'get' });

export const createPurchaseOrder = (data: PurchaseOrder) =>
  request({ url: '/cangxu/purchase-orders', method: 'post', data });

export const updatePurchaseOrder = (id: string | number, data: PurchaseOrder) =>
  request({ url: `/cangxu/purchase-orders/${id}`, method: 'put', data });

export const submitPurchaseOrder = (id: string | number) =>
  request({ url: `/cangxu/purchase-orders/${id}/submit`, method: 'post' });

export const approvePurchaseOrder = (id: string | number) =>
  request({ url: `/cangxu/purchase-orders/${id}/approve`, method: 'post' });

export const rejectPurchaseOrder = (id: string | number, reason: string) =>
  request({ url: `/cangxu/purchase-orders/${id}/reject`, method: 'post', data: { reason } });

export const cancelPurchaseOrder = (id: string | number) =>
  request({ url: `/cangxu/purchase-orders/${id}/cancel`, method: 'post' });

export const receivePurchaseOrder = (id: string | number, requestKey: string) =>
  request({
    url: `/cangxu/purchase-orders/${id}/receive`,
    method: 'post',
    headers: { 'X-Idempotency-Key': requestKey }
  });

export const pagePurchaseReceipts = (params: any) =>
  request({ url: '/cangxu/purchase-receipts', method: 'get', params });

export const getPurchaseReceiptDetail = (id: string | number) =>
  request({ url: `/cangxu/purchase-receipts/${id}`, method: 'get' });
