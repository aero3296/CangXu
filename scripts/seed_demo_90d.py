#!/usr/bin/env python3
"""
仓序（CangXu）独立 90 天多仓演示数据生成器。
仅限手动对独立空库/同 seed 演示库执行，禁止接入 Flyway，禁止写生产或日常开发库。
"""
import argparse
import csv
import datetime as dt
import os
import random
import subprocess
import sys
from pathlib import Path

BASE_ID = 7000000000000000000


def run_mysql(container: str, pwd: str, db: str, sql: str) -> str:
    cmd = ["docker", "exec", "-i", container, "mysql", "--default-character-set=utf8mb4", "--local-infile=1", "-uroot", f"-p{pwd}", db, "-N", "-e", sql]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if proc.returncode != 0:
        raise RuntimeError(f"MySQL error: {proc.stderr.strip()}")
    return proc.stdout.strip()


def load_csv(container: str, pwd: str, db: str, table: str, cols: list[str], path: Path) -> None:
    cpath = f"/tmp/{path.name}"
    subprocess.run(["docker", "cp", str(path), f"{container}:{cpath}"], check=True)
    col_list = ", ".join(cols)
    sql = (
        f"LOAD DATA LOCAL INFILE '{cpath}' INTO TABLE {table} CHARACTER SET utf8mb4 "
        f"FIELDS TERMINATED BY ',' OPTIONALLY ENCLOSED BY '\"' LINES TERMINATED BY '\\n' "
        f"({col_list});"
    )
    run_mysql(container, pwd, db, sql)
    subprocess.run(["docker", "exec", container, "rm", "-f", cpath], check=False)


def main() -> None:
    parser = argparse.ArgumentParser(description="仓序独立 90 天演示数据生成器")
    parser.add_argument("--container", default="cangxu-r3-mysql")
    parser.add_argument("--db", default="cangxu_r3_demo90")
    parser.add_argument("--password", default="cangxu_r3_root")
    parser.add_argument("--seed", type=int, default=20261217)
    parser.add_argument("--end-date", default="2026-12-17")
    parser.add_argument("--skus", type=int, default=220)
    parser.add_argument("--purchases", type=int, default=300)
    parser.add_argument("--sales", type=int, default=1000)
    args = parser.parse_args()

    marker = f"DEMO90_SEED_{args.seed}"
    end_d = dt.date.fromisoformat(args.end_date)
    rng = random.Random(args.seed)

    # 防重与防误写校验
    existing_po = int(run_mysql(args.container, args.password, args.db, "SELECT COUNT(*) FROM cx_purchase_order;") or "0")
    existing_inv = int(run_mysql(args.container, args.password, args.db, "SELECT COUNT(*) FROM cx_inventory;") or "0")
    marker_cnt = int(run_mysql(args.container, args.password, args.db, f"SELECT COUNT(*) FROM cx_warehouse WHERE remark LIKE '%{marker}%';") or "0")
    if marker_cnt > 0:
        print(f"[ABORT] 目标库 {args.db} 已存在 {marker} 演示数据，拒绝重复写入记账。")
        sys.exit(2)
    if existing_po > 0 or existing_inv > 0:
        print(f"[ABORT] 目标库 {args.db} 非空且归属未知（cx_purchase_order={existing_po}, cx_inventory={existing_inv}），拒绝写入。")
        sys.exit(3)

    tmp_dir = Path(os.environ.get("TEMP", r"E:\Dev\Temp\CangXu-r3-demo90")) / f"seed_{args.seed}"
    tmp_dir.mkdir(parents=True, exist_ok=True)

    # 读取 V4 已有的两个仓库和演示 SKU（如无则创建）
    wh_rows = run_mysql(args.container, args.password, args.db, "SELECT id, code, name FROM cx_warehouse ORDER BY id;").splitlines()
    wh_ids = []
    for ln in wh_rows:
        parts = ln.split("\t")
        if len(parts) >= 3:
            wh_ids.append((int(parts[0]), parts[1], parts[2]))

    extra_wh = []
    if len(wh_ids) < 3:
        hb_id = BASE_ID + 1001
        extra_wh.append((hb_id, "WH-HB", "华北中心仓", "北京市大兴区仓序智慧物流园C区", "赵华北仓", "13800000006", "0", f"90天演示扩展仓 {marker}", 1761100000000000001))
        wh_ids.append((hb_id, "WH-HB", "华北中心仓"))
    # 标记 WH-HD 已由本脚本注入 marker（不改编码/名称）
    run_mysql(args.container, args.password, args.db, f"UPDATE cx_warehouse SET remark = CONCAT(IFNULL(remark,''), ' [{marker}]') WHERE id = {wh_ids[0][0]};")

    # 补充主仓库权限给 admin/manager01/buyer01/sales01（若 WH-HB 为新仓）
    uw_extra = []
    if extra_wh:
        for idx, uid in enumerate([2000000000000000001, 2000000000000000002, 2000000000000000005], start=1):
            uw_extra.append((BASE_ID + 2000 + idx, uid, extra_wh[0][0], 1761100000000000001))

    # 读取已有 SKU，不足 args.skus 则补足
    existing_skus = []
    for ln in run_mysql(args.container, args.password, args.db, "SELECT id, sku_code, sku_name, purchase_price, sale_price, safety_stock FROM cx_sku ORDER BY id;").splitlines():
        p = ln.split("\t")
        if len(p) >= 6:
            existing_skus.append({
                "id": int(p[0]), "code": p[1], "name": p[2],
                "p_price": float(p[3]), "s_price": float(p[4]), "safety": int(p[5])
            })

    new_skus = []
    prod_ids = [3000000000000000301, 3000000000000000302, 3000000000000000303, 3000000000000000304]
    idx = 1
    while len(existing_skus) + len(new_skus) < args.skus:
        sid = BASE_ID + 10000 + idx
        code = f"SKU-D90-{idx:03d}"
        name = f"演示数码单品-{idx:03d}"
        pp = round(rng.uniform(80, 1200), 2)
        sp = round(pp * rng.uniform(1.25, 1.55), 2)
        safety = rng.choice([10, 15, 20, 30])
        pid = prod_ids[(idx - 1) % len(prod_ids)]
        new_skus.append((sid, pid, code, name, "标准版", f"{pp:.2f}", f"{sp:.2f}", safety, "0", 1761100000000000001))
        existing_skus.append({"id": sid, "code": code, "name": name, "p_price": pp, "s_price": sp, "safety": safety})
        idx += 1

    # 读取供应商与客户
    sup_list = [tuple(ln.split("\t")) for ln in run_mysql(args.container, args.password, args.db, "SELECT id, name FROM cx_supplier ORDER BY id;").splitlines() if ln]
    cus_list = [tuple(ln.split("\t")) for ln in run_mysql(args.container, args.password, args.db, "SELECT id, name FROM cx_customer ORDER BY id;").splitlines() if ln]

    # 内存库存账本：(wh_id, sku_id) -> {inv_id, on_hand, reserved, version}
    inv_map: dict[tuple[int, int], dict] = {}
    next_inv_id = BASE_ID + 100000
    next_ledger_id = BASE_ID + 200000
    next_res_id = BASE_ID + 300000
    ledgers = []
    reservations = []

    def get_inv(wh_id: int, sku_id: int) -> dict:
        nonlocal next_inv_id
        k = (wh_id, sku_id)
        if k not in inv_map:
            next_inv_id += 1
            inv_map[k] = {"id": next_inv_id, "wh": wh_id, "sku": sku_id, "on_hand": 0, "reserved": 0, "ver": 0, "upd": f"{end_d} 09:00:00"}
        return inv_map[k]

    def append_ledger(inv: dict, action: str, src_type: str, src_id: int, src_no: str, doc_no: str | None, line_id: int, oh_delta: int, res_delta: int, ts: str):
        nonlocal next_ledger_id
        next_ledger_id += 1
        inv["ver"] += 1
        oh_b, res_b = inv["on_hand"], inv["reserved"]
        inv["on_hand"] += oh_delta
        inv["reserved"] += res_delta
        inv["upd"] = ts
        ledgers.append([
            next_ledger_id, inv["id"], inv["wh"], inv["sku"], inv["ver"],
            action, src_type, src_id, src_no, doc_no or "\\N", line_id,
            oh_b, oh_delta, inv["on_hand"], res_b, res_delta, inv["reserved"],
            1761100000000000001, "陈管理员", f"{marker}-{next_ledger_id}", ts
        ])

    po_rows, po_items, pr_rows, pr_items = [], [], [], []
    so_rows, so_items, sd_rows, sd_items = [], [], [], []

    # 1) 生成 300 张采购单（覆盖连续 90 天，前 275 张已完成入库，15 张待收货，10 张待审核）
    # 确保 WH-HD 的 SKU-KB-87-RED 保留独立清晰余额，也作为常规多仓数据一部分
    for i in range(1, args.purchases + 1):
        day_offset = int((i - 1) * 90 / args.purchases)
        d = end_d - dt.timedelta(days=89 - day_offset)
        ts = f"{d.isoformat()} {rng.randint(9,17):02d}:{rng.randint(0,59):02d}:00"
        wh_id = wh_ids[(i - 1) % len(wh_ids)][0]
        sup_id, sup_name = sup_list[(i - 1) % len(sup_list)]
        sku = existing_skus[(i - 1) % len(existing_skus)]
        qty = rng.randint(40, 120)
        if i == 1:
            # 保底给低库存演示保留一个库存低于安全库存的 SKU
            qty = 5
        unit_p = sku["p_price"]
        amt = round(qty * unit_p, 2)
        po_id = BASE_ID + 500000 + i
        po_no = f"PO-D90-{d.strftime('%Y%m%d')}-{i:04d}"
        po_item_id = BASE_ID + 600000 + i

        if i <= args.purchases - 25:
            status = "COMPLETED"
            rec_ts = ts
            pr_id = BASE_ID + 700000 + i
            pr_no = f"PR-D90-{d.strftime('%Y%m%d')}-{i:04d}"
            po_rows.append([po_id, po_no, wh_id, int(sup_id), sup_name, status, qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, 1761100000000000001, ts, 1761100000000000001, rec_ts, "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, rec_ts])
            po_items.append([po_item_id, po_id, 1, sku["id"], sku["code"], sku["name"], "标准版", qty, f"{unit_p:.2f}", f"{amt:.2f}"])
            pr_rows.append([pr_id, pr_no, po_id, po_no, wh_id, int(sup_id), qty, f"{amt:.2f}", 1761100000000000001, "陈管理员", rec_ts, rec_ts])
            pr_items.append([BASE_ID + 800000 + i, pr_id, po_item_id, sku["id"], sku["code"], sku["name"], qty, f"{unit_p:.2f}", f"{amt:.2f}"])
            inv = get_inv(wh_id, sku["id"])
            append_ledger(inv, "PURCHASE_IN", "PURCHASE_ORDER", po_id, po_no, pr_no, po_item_id, qty, 0, rec_ts)
        elif i <= args.purchases - 10:
            status = "PENDING_RECEIPT"
            po_rows.append([po_id, po_no, wh_id, int(sup_id), sup_name, status, qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, 1761100000000000001, ts, "\\N", "\\N", "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts])
            po_items.append([po_item_id, po_id, 1, sku["id"], sku["code"], sku["name"], "标准版", qty, f"{unit_p:.2f}", f"{amt:.2f}"])
        else:
            status = "PENDING_APPROVAL"
            po_rows.append([po_id, po_no, wh_id, int(sup_id), sup_name, status, qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, "\\N", "\\N", "\\N", "\\N", "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts])
            po_items.append([po_item_id, po_id, 1, sku["id"], sku["code"], sku["name"], "标准版", qty, f"{unit_p:.2f}", f"{amt:.2f}"])

    # 2) 生成 1,000 张销售单（包含最近 7 天趋势、已完成出库、待出库预占、取消释放、待审核、缺货待审）
    inv_keys = list(inv_map.keys())
    for j in range(1, args.sales + 1):
        day_offset = int((j - 1) * 90 / args.sales)
        d = end_d - dt.timedelta(days=89 - day_offset)
        ts = f"{d.isoformat()} {rng.randint(10,19):02d}:{rng.randint(0,59):02d}:00"
        wh_id, sku_id = inv_keys[(j - 1) % len(inv_keys)]
        inv = inv_map[(wh_id, sku_id)]
        sku = next(s for s in existing_skus if s["id"] == sku_id)
        cus_id, cus_name = cus_list[(j - 1) % len(cus_list)]
        so_id = BASE_ID + 1000000 + j
        so_no = f"SO-D90-{d.strftime('%Y%m%d')}-{j:04d}"
        so_item_id = BASE_ID + 1100000 + j

        avail = inv["on_hand"] - inv["reserved"]
        if j > args.sales - 15:
            # 待审核（包含明显缺货待审单）
            qty = max(avail + 10, 15) if j > args.sales - 5 else rng.randint(1, 5)
            amt = round(qty * sku["s_price"], 2)
            so_rows.append([so_id, so_no, wh_id, int(cus_id), cus_name, "PENDING_APPROVAL", qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, "\\N", "\\N", "\\N", "\\N", "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts])
            so_items.append([so_item_id, so_id, 1, sku_id, sku["code"], sku["name"], "标准版", qty, f"{sku['s_price']:.2f}", f"{amt:.2f}"])
        elif avail >= 2 and j > args.sales - 35:
            # 待出库（保持 ACTIVE 预占）
            qty = min(avail, rng.randint(1, 4))
            amt = round(qty * sku["s_price"], 2)
            so_rows.append([so_id, so_no, wh_id, int(cus_id), cus_name, "PENDING_DELIVERY", qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, 1761100000000000001, ts, "\\N", "\\N", "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts])
            so_items.append([so_item_id, so_id, 1, sku_id, sku["code"], sku["name"], "标准版", qty, f"{sku['s_price']:.2f}", f"{amt:.2f}"])
            next_res_id += 1
            reservations.append([next_res_id, inv["id"], wh_id, sku_id, so_id, so_item_id, qty, "ACTIVE", ts, ts])
            append_ledger(inv, "SALES_RESERVE", "SALES_ORDER", so_id, so_no, None, so_item_id, 0, qty, ts)
        elif avail >= 2 and j % 10 == 0:
            # 取消释放（先预占后释放）
            qty = min(avail, rng.randint(1, 3))
            amt = round(qty * sku["s_price"], 2)
            so_rows.append([so_id, so_no, wh_id, int(cus_id), cus_name, "CANCELLED", qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, 1761100000000000001, ts, "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts, 1761100000000000001, ts])
            so_items.append([so_item_id, so_id, 1, sku_id, sku["code"], sku["name"], "标准版", qty, f"{sku['s_price']:.2f}", f"{amt:.2f}"])
            next_res_id += 1
            reservations.append([next_res_id, inv["id"], wh_id, sku_id, so_id, so_item_id, qty, "RELEASED", ts, ts])
            append_ledger(inv, "SALES_RESERVE", "SALES_ORDER", so_id, so_no, None, so_item_id, 0, qty, ts)
            append_ledger(inv, "SALES_RELEASE", "SALES_ORDER", so_id, so_no, None, so_item_id, 0, -qty, ts)
        elif avail >= 1:
            # 已完成出库（先预占后出库）
            qty = min(avail, rng.randint(1, 3))
            amt = round(qty * sku["s_price"], 2)
            sd_id = BASE_ID + 1200000 + j
            sd_no = f"SD-D90-{d.strftime('%Y%m%d')}-{j:04d}"
            so_rows.append([so_id, so_no, wh_id, int(cus_id), cus_name, "COMPLETED", qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, 1761100000000000001, ts, 1761100000000000001, ts, "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts])
            so_items.append([so_item_id, so_id, 1, sku_id, sku["code"], sku["name"], "标准版", qty, f"{sku['s_price']:.2f}", f"{amt:.2f}"])
            sd_rows.append([sd_id, sd_no, so_id, so_no, wh_id, int(cus_id), qty, f"{amt:.2f}", 1761100000000000001, "陈管理员", ts, ts])
            sd_items.append([BASE_ID + 1300000 + j, sd_id, so_item_id, sku_id, sku["code"], sku["name"], qty, f"{sku['s_price']:.2f}", f"{amt:.2f}"])
            next_res_id += 1
            reservations.append([next_res_id, inv["id"], wh_id, sku_id, so_id, so_item_id, qty, "CONSUMED", ts, ts])
            append_ledger(inv, "SALES_RESERVE", "SALES_ORDER", so_id, so_no, None, so_item_id, 0, qty, ts)
            append_ledger(inv, "SALES_OUT", "SALES_ORDER", so_id, so_no, sd_no, so_item_id, -qty, -qty, ts)
        else:
            # 库存不足转为待审核缺货单
            qty = rng.randint(5, 10)
            amt = round(qty * sku["s_price"], 2)
            so_rows.append([so_id, so_no, wh_id, int(cus_id), cus_name, "PENDING_APPROVAL", qty, f"{amt:.2f}", marker, "\\N", 1761100000000000001, ts, "\\N", "\\N", "\\N", "\\N", "\\N", "\\N", 1761100000000000001, ts, 1761100000000000001, ts])
            so_items.append([so_item_id, so_id, 1, sku_id, sku["code"], sku["name"], "标准版", qty, f"{sku['s_price']:.2f}", f"{amt:.2f}"])

    def write_csv(name: str, data: list[list]):
        p = tmp_dir / name
        with p.open("w", newline="", encoding="utf-8") as f:
            csv.writer(f, lineterminator="\n").writerows(data)
        return p

    run_mysql(args.container, args.password, args.db, "SET GLOBAL local_infile = 1;")
    if extra_wh:
        load_csv(args.container, args.password, args.db, "cx_warehouse", ["id", "code", "name", "address", "contact", "phone", "status", "remark", "create_by"], write_csv("wh.csv", extra_wh))
    if uw_extra:
        load_csv(args.container, args.password, args.db, "cx_user_warehouse", ["id", "user_id", "warehouse_id", "create_by"], write_csv("uw.csv", uw_extra))
    if new_skus:
        load_csv(args.container, args.password, args.db, "cx_sku", ["id", "product_id", "sku_code", "sku_name", "spec_text", "purchase_price", "sale_price", "safety_stock", "status", "create_by"], write_csv("sku.csv", new_skus))
    inv_rows = [[v["id"], v["wh"], v["sku"], v["on_hand"], v["reserved"], v["ver"], v["upd"]] for v in inv_map.values()]
    load_csv(args.container, args.password, args.db, "cx_inventory", ["id", "warehouse_id", "sku_id", "on_hand_qty", "reserved_qty", "balance_version", "update_time"], write_csv("inv.csv", inv_rows))
    load_csv(args.container, args.password, args.db, "cx_purchase_order", ["id","order_no","warehouse_id","supplier_id","supplier_name","status","total_qty","total_amount","remark","reject_reason","submit_by","submit_time","approve_by","approve_time","receive_by","receive_time","cancel_by","cancel_time","create_by","create_time","update_by","update_time"], write_csv("po.csv", po_rows))
    load_csv(args.container, args.password, args.db, "cx_purchase_item", ["id","order_id","line_no","sku_id","sku_code","sku_name","spec_text","qty","unit_price","line_amount"], write_csv("po_item.csv", po_items))
    load_csv(args.container, args.password, args.db, "cx_purchase_receipt", ["id","receipt_no","purchase_order_id","purchase_order_no","warehouse_id","supplier_id","total_qty","total_amount","operator_id","operator_name","receive_time","create_time"], write_csv("pr.csv", pr_rows))
    load_csv(args.container, args.password, args.db, "cx_purchase_receipt_item", ["id","receipt_id","purchase_item_id","sku_id","sku_code","sku_name","qty","unit_price","line_amount"], write_csv("pr_item.csv", pr_items))
    load_csv(args.container, args.password, args.db, "cx_sales_order", ["id","order_no","warehouse_id","customer_id","customer_name","status","total_qty","total_amount","remark","reject_reason","submit_by","submit_time","approve_by","approve_time","deliver_by","deliver_time","cancel_by","cancel_time","create_by","create_time","update_by","update_time"], write_csv("so.csv", so_rows))
    load_csv(args.container, args.password, args.db, "cx_sales_item", ["id","order_id","line_no","sku_id","sku_code","sku_name","spec_text","qty","unit_price","line_amount"], write_csv("so_item.csv", so_items))
    load_csv(args.container, args.password, args.db, "cx_sales_delivery", ["id","delivery_no","sales_order_id","sales_order_no","warehouse_id","customer_id","total_qty","total_amount","operator_id","operator_name","deliver_time","create_time"], write_csv("sd.csv", sd_rows))
    load_csv(args.container, args.password, args.db, "cx_sales_delivery_item", ["id","delivery_id","sales_item_id","sku_id","sku_code","sku_name","qty","unit_price","line_amount"], write_csv("sd_item.csv", sd_items))
    load_csv(args.container, args.password, args.db, "cx_stock_reservation", ["id","inventory_id","warehouse_id","sku_id","sales_order_id","sales_item_id","reserved_qty","status","create_time","update_time"], write_csv("res.csv", reservations))
    load_csv(args.container, args.password, args.db, "cx_stock_ledger", ["id","inventory_id","warehouse_id","sku_id","balance_version","action_type","source_order_type","source_order_id","source_order_no","source_doc_no","source_line_id","on_hand_before","on_hand_delta","on_hand_after","reserved_before","reserved_delta","reserved_after","operator_id","operator_name","request_key","occurred_at"], write_csv("ledger.csv", ledgers))

    print(f"DEMO90_SEED_DONE seed={args.seed} wh={len(wh_ids)} skus={len(existing_skus)} po={len(po_rows)} so={len(so_rows)} inv={len(inv_rows)} ledgers={len(ledgers)}")


if __name__ == "__main__":
    main()
