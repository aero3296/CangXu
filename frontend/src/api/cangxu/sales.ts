import request from '@/utils/request';

export interface SalesOrderItem {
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

export interface SalesDelivery {
  id: string | number;
  deliveryNo: string;
  salesOrderId: string | number;
  salesOrderNo: string;
  warehouseId: string | number;
  warehouseName?: string;
  customerId: string | number;
  customerName?: string;
  totalQty: number;
  totalAmount: number;
  operatorName: string;
  deliverTime: string;
  items?: SalesOrderItem[];
}

export interface SalesOrder {
  id?: string | number;
  orderNo?: string;
  warehouseId?: string | number;
  warehouseName?: string;
  customerId?: string | number;
  customerName?: string;
  status?: string;
  totalQty?: number;
  totalAmount?: number;
  remark?: string;
  rejectReason?: string;
  submitTime?: string;
  approveTime?: string;
  deliverTime?: string;
  cancelTime?: string;
  createTime?: string;
  items: SalesOrderItem[];
  delivery?: SalesDelivery;
}

export const pageSalesOrders = (params: any) =>
  request({ url: '/cangxu/sales-orders', method: 'get', params });

export const getSalesOrderDetail = (id: string | number) =>
  request({ url: `/cangxu/sales-orders/${id}`, method: 'get' });

export const createSalesOrder = (data: SalesOrder) =>
  request({ url: '/cangxu/sales-orders', method: 'post', data });

export const updateSalesOrder = (id: string | number, data: SalesOrder) =>
  request({ url: `/cangxu/sales-orders/${id}`, method: 'put', data });

export const submitSalesOrder = (id: string | number) =>
  request({ url: `/cangxu/sales-orders/${id}/submit`, method: 'post' });

export const approveSalesOrder = (id: string | number, requestKey: string) =>
  request({
    url: `/cangxu/sales-orders/${id}/approve`,
    method: 'post',
    headers: { 'X-Idempotency-Key': requestKey }
  });

export const rejectSalesOrder = (id: string | number, reason: string) =>
  request({ url: `/cangxu/sales-orders/${id}/reject`, method: 'post', data: { reason } });

export const cancelSalesOrder = (id: string | number, requestKey: string) =>
  request({
    url: `/cangxu/sales-orders/${id}/cancel`,
    method: 'post',
    headers: { 'X-Idempotency-Key': requestKey }
  });

export const deliverSalesOrder = (id: string | number, requestKey: string) =>
  request({
    url: `/cangxu/sales-orders/${id}/deliver`,
    method: 'post',
    headers: { 'X-Idempotency-Key': requestKey }
  });

export const pageSalesDeliveries = (params: any) =>
  request({ url: '/cangxu/sales-deliveries', method: 'get', params });

export const getSalesDeliveryDetail = (id: string | number) =>
  request({ url: `/cangxu/sales-deliveries/${id}`, method: 'get' });
