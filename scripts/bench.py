#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
短链服务压测脚本（仅用标准库，无需 pip 安装）。

用法：
    # 1) 先创建一批短链，用于读取压测
    python3 scripts/bench.py seed --base-url http://localhost:18090 --count 2000

    # 2) 压测跳转接口（走缓存路径）
    python3 scripts/bench.py redirect --base-url http://localhost:18090 --threads 50 --requests 200

    # 3) 压测创建接口（走发号 + 落库路径）
    python3 scripts/bench.py create --base-url http://localhost:18090 --threads 20 --requests 100

注意：如果服务端开启了按 IP 限流（默认 100 QPS），压测数字会被 429 截断。
压测时应把 limit 调大，例如：
    java -jar target/shortlink.jar --shortlink.limit-qps=1000000
"""

import argparse
import http.client
import json
import random
import threading
import time
from urllib.parse import urlparse


def new_conn(base_url: str) -> http.client.HTTPConnection:
    parsed = urlparse(base_url)
    host = parsed.hostname or "localhost"
    port = parsed.port or 80
    return http.client.HTTPConnection(host, port, timeout=10)


def seed(args):
    conn = new_conn(args.base_url)
    codes = []
    t0 = time.time()
    for i in range(args.count):
        body = json.dumps({"url": "https://example.com/article/%d?from=bench" % i})
        conn.request("POST", "/api/shorten", body, {"Content-Type": "application/json"})
        resp = conn.getresponse()
        payload = resp.read().decode("utf-8")
        if resp.status != 200:
            print("seed failed at %d: %s %s" % (i, resp.status, payload))
            return
        codes.append(json.loads(payload)["data"]["code"])
    elapsed = time.time() - t0
    with open(args.out, "w", encoding="utf-8") as f:
        f.write("\n".join(codes))
    print("已创建 %d 条短链，耗时 %.2fs，写入 %s" % (len(codes), elapsed, args.out))


def run_load(args, mode):
    latencies = []
    errors = []
    lock = threading.Lock()

    if mode == "redirect":
        with open(args.codes, "r", encoding="utf-8") as f:
            codes = [line.strip() for line in f if line.strip()]
        if not codes:
            raise SystemExit("短码文件为空，请先执行 seed")
    else:
        codes = None

    def worker(thread_id):
        conn = new_conn(args.base_url)
        local = []
        local_err = 0
        rnd = random.Random(thread_id)
        for i in range(args.requests):
            t0 = time.perf_counter()
            try:
                if mode == "redirect":
                    code = codes[rnd.randrange(len(codes))]
                    conn.request("GET", "/" + code)
                    resp = conn.getresponse()
                    resp.read()
                    ok = resp.status in (301, 302)
                else:
                    body = json.dumps({"url": "https://example.com/dyn/%d-%d" % (thread_id, i)})
                    conn.request("POST", "/api/shorten", body, {"Content-Type": "application/json"})
                    resp = conn.getresponse()
                    resp.read()
                    ok = resp.status == 200
                if not ok:
                    local_err += 1
            except Exception:
                local_err += 1
                conn.close()
                conn = new_conn(args.base_url)
            local.append((time.perf_counter() - t0) * 1000.0)
        with lock:
            latencies.extend(local)
            if local_err:
                errors.append(local_err)
        conn.close()

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(args.threads)]
    t0 = time.perf_counter()
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    total = time.perf_counter() - t0

    latencies.sort()
    n = len(latencies)
    total_requests = args.threads * args.requests

    def pct(p):
        if not latencies:
            return 0.0
        idx = min(n - 1, int(round((p / 100.0) * n)))
        return latencies[idx]

    print("=" * 52)
    print("模式            : %s" % mode)
    print("并发线程        : %d" % args.threads)
    print("总请求          : %d" % total_requests)
    print("总耗时          : %.3f s" % total)
    print("QPS             : %.1f" % (total_requests / total))
    print("平均延迟        : %.2f ms" % (sum(latencies) / n if n else 0))
    print("P50 / P95 / P99 : %.2f ms / %.2f ms / %.2f ms" % (pct(50), pct(95), pct(99)))
    print("失败请求        : %d" % sum(errors))
    print("=" * 52)


def main():
    parser = argparse.ArgumentParser(description="短链服务压测")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_seed = sub.add_parser("seed", help="批量创建短链")
    p_seed.add_argument("--base-url", default="http://localhost:8080")
    p_seed.add_argument("--count", type=int, default=2000)
    p_seed.add_argument("--out", default="scripts/codes.txt")
    p_seed.set_defaults(func=seed)

    for name in ("redirect", "create"):
        p = sub.add_parser(name, help="压测 %s 接口" % name)
        p.add_argument("--base-url", default="http://localhost:8080")
        p.add_argument("--threads", type=int, default=50)
        p.add_argument("--requests", type=int, default=200, help="每个线程的请求数")
        p.add_argument("--codes", default="scripts/codes.txt")
        p.set_defaults(func=lambda a, m=name: run_load(a, m))

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
