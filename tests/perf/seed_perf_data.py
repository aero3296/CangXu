import csv
import os
import subprocess
import time
from pathlib import Path

TEMP_DIR = Path(os.environ.get("TEMP", r"E:\Dev\Temp\CangXu-r2-perf")) / "perf_csv"
TEMP_DIR.mkdir(parents=True, exist_ok=True)

MYSQL_CONTAINER = os.environ.get("CANGXU_PERF_MYSQL_CONTAINER", "cangxu-r2-mysql")
MYSQL_DB = os.environ.get("CANGXU_PERF_DB", "cangxu_r2_perf")
MYSQL_PWD = os.environ.get("CANGXU_PERF_PWD", "cangxu_r2_root")

SKU_COUNT = int(os.environ.get("PERF_SKU_COUNT", "100000"))
ORDER_COUNT = int(os.environ.get("PERF_ORDER_COUNT", "100000"))
LEDGER_PER_INV = int(os.environ.get("PERF_LEDGER_PER_INV", "10"))  # 100k * 10 = 1,000,000
POOL_COUNT = int(os.environ.get("PERF_POOL_COUNT", "4"))
ORDERS_PER_POOL = int(os.environ.get("PERF_ORDERS_PER_POOL", "200"))

WH_HD_ID = 3000000000000000001
PROD_ID = 3000000000000000301
CUST_ID = 3000000000000000601
NOW_STR = "2026-12-17 04:00:00"


def run_mysql(sql: str) -> None:
    cmd = [
        "docker", "exec", "-i", MYSQL_CONTAINER,
        "mysql", "--local-infile=1", "-uroot", f"-p{MYSQL_PWD}", MYSQL_DB, "-e", sql
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8")
    if proc.returncode != 0:
        raise RuntimeError(f"MySQL error: {proc.stderr}")


def load_local(table: str, cols: list[str], csv_path: Path) -> None:
    cpath = f"/tmp/{csv_path.name}"
    subprocess.run(["docker", "cp", str(csv_path), f"{MYSQL_CONTAINER}:{cpath}"], check=True)
    col_list = ", ".join(cols)
    sql = (
        f"LOAD DATA LOCAL INFILE '{cpath}' INTO TABLE {table} "
        f"FIELDS TERMINATED BY ',' OPTIONALLY ENCLOSED BY '\"' LINES TERMINATED BY '\\n' "
        f"({col_list});"
    )
    run_mysql(sql)
    subprocess.run(["docker", "exec", MYSQL_CONTAINER, "rm", "-f", cpath], check=False)


def main() -> None:
    t0 = time.time()
    print(f"[SEED] Generating CSVs in {TEMP_DIR} (SKUs={SKU_COUNT}, Orders={ORDER_COUNT}, Ledgers={SKU_COUNT * LEDGER_PER_INV}, HotPools={POOL_COUNT}x{ORDERS_PER_POOL})...")

    sku_csv = TEMP_DIR / "cx_sku.csv"
    with sku_csv.open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")
        for p in range(1, POOL_COUNT + 1):
            w.writerow([
                5090000000000000000 + p, PROD_ID, f"HOT-SKU-POOL-{p}", f"热销压测池商品-{p}",
                "标准规格", "100.00", "200.00", 10, "0", 1, NOW_STR, 1, NOW_STR
            ])
        for i in range(1, SKU_COUNT + 1):
            w.writerow([
                5000000000000000000 + i, PROD_ID, f"PERF-SKU-{i:06d}", f"压测商品-{i:06d}",
                "标准规格", "100.00", "150.00", 10, "0", 1, NOW_STR, 1, NOW_STR
            ])

    inv_csv = TEMP_DIR / "cx_inventory.csv"
    with inv_csv.open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")
        for p in range(1, POOL_COUNT + 1):
            w.writerow([5190000000000000000 + p, WH_HD_ID, 5090000000000000000 + p, 200, 0, 1, NOW_STR])
        for i in range(1, SKU_COUNT + 1):
            w.writerow([
                5100000000000000000 + i, WH_HD_ID, 5000000000000000000 + i,
                100, 0, LEDGER_PER_INV, NOW_STR
            ])

    order_csv = TEMP_DIR / "cx_sales_order.csv"
    item_csv = TEMP_DIR / "cx_sales_item.csv"
    with order_csv.open("w", newline="", encoding="utf-8") as fo, item_csv.open("w", newline="", encoding="utf-8") as fi:
        wo = csv.writer(fo, lineterminator="\n")
        wi = csv.writer(fi, lineterminator="\n")
        for i in range(1, ORDER_COUNT + 1):
            oid = 5200000000000000000 + i
            status = "COMPLETED" if i % 5 != 0 else "CANCELLED"
            wo.writerow([oid, f"SO-PERF-{i:06d}", WH_HD_ID, CUST_ID, "压测客户", status, 5, "750.00", NOW_STR, NOW_STR])
            wi.writerow([oid, oid, 1, 5000000000000000000 + ((i - 1) % SKU_COUNT) + 1, f"PERF-SKU-{((i - 1) % SKU_COUNT) + 1:06d}", "压测商品", "标准规格", 5, "150.00", "750.00"])
        for p in range(1, POOL_COUNT + 1):
            hot_sku_id = 5090000000000000000 + p
            for k in range(1, ORDERS_PER_POOL + 1):
                seq = (p - 1) * ORDERS_PER_POOL + k
                oid = 5290000000000000000 + seq
                wo.writerow([oid, f"SO-HOT-{p}-{k:03d}", WH_HD_ID, CUST_ID, "热销抢占客户", "PENDING_APPROVAL", 5, "1000.00", NOW_STR, NOW_STR])
                wi.writerow([oid, oid, 1, hot_sku_id, f"HOT-SKU-POOL-{p}", f"热销压测池商品-{p}", "标准规格", 5, "200.00", "1000.00"])

    ledger_csv = TEMP_DIR / "cx_stock_ledger.csv"
    with ledger_csv.open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")
        for p in range(1, POOL_COUNT + 1):
            lid = 5390000000000000000 + p
            w.writerow([
                lid, 5190000000000000000 + p, WH_HD_ID, 5090000000000000000 + p, 1,
                "PURCHASE_IN", "PURCHASE_ORDER", 5990000000000000000 + p, f"PO-HOT-INIT-{p}", f"RC-HOT-INIT-{p}", lid,
                0, 200, 200, 0, 0, 0, 1, "perf-init", f"perf-hot-init-{p}", NOW_STR
            ])
        lid = 5300000000000000000
        for i in range(1, SKU_COUNT + 1):
            inv_id = 5100000000000000000 + i
            sku_id = 5000000000000000000 + i
            for v in range(1, LEDGER_PER_INV + 1):
                lid += 1
                before = (v - 1) * 10
                after = v * 10
                w.writerow([
                    lid, inv_id, WH_HD_ID, sku_id, v,
                    "PURCHASE_IN", "PURCHASE_ORDER", 5900000000000000000 + i, f"PO-PERF-{i:06d}", f"RC-PERF-{i:06d}", lid,
                    before, 10, after, 0, 0, 0, 1, "perf-init", f"perf-init-{i}-{v}", NOW_STR
                ])

    print(f"[SEED] CSVs generated in {time.time() - t0:.2f}s. Loading into {MYSQL_CONTAINER}/{MYSQL_DB}...")
    run_mysql("SET GLOBAL local_infile = 1;")
    t1 = time.time()
    load_local("cx_sku", ["id", "product_id", "sku_code", "sku_name", "spec_text", "purchase_price", "sale_price", "safety_stock", "status", "create_by", "create_time", "update_by", "update_time"], sku_csv)
    load_local("cx_inventory", ["id", "warehouse_id", "sku_id", "on_hand_qty", "reserved_qty", "balance_version", "update_time"], inv_csv)
    load_local("cx_sales_order", ["id", "order_no", "warehouse_id", "customer_id", "customer_name", "status", "total_qty", "total_amount", "create_time", "update_time"], order_csv)
    load_local("cx_sales_item", ["id", "order_id", "line_no", "sku_id", "sku_code", "sku_name", "spec_text", "qty", "unit_price", "line_amount"], item_csv)
    load_local("cx_stock_ledger", [
        "id", "inventory_id", "warehouse_id", "sku_id", "balance_version",
        "action_type", "source_order_type", "source_order_id", "source_order_no", "source_doc_no", "source_line_id",
        "on_hand_before", "on_hand_delta", "on_hand_after", "reserved_before", "reserved_delta", "reserved_after",
        "operator_id", "operator_name", "request_key", "occurred_at"
    ], ledger_csv)
    print(f"[SEED] All tables loaded in {time.time() - t1:.2f}s (total {time.time() - t0:.2f}s)")


if __name__ == "__main__":
    main()
