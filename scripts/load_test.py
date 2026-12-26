"""在本机专用验收环境测量合同列表查询。每个虚拟用户每 2 秒发起一次查询。"""
import argparse
import concurrent.futures
import math
import os
import statistics
import threading
import time

import requests


def run():
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=18082)
    parser.add_argument("--seconds", type=int, default=600)
    args = parser.parse_args()
    scheme = "https" if os.getenv("ACCEPTANCE_TLS") == "1" else "http"
    api = f"{scheme}://127.0.0.1:{args.port}/api"
    login = requests.post(api + "/auth/login", json={"username": "operator1", "password": "123456"}, timeout=10)
    login.raise_for_status()
    headers = {"Authorization": "Bearer " + login.json()["data"]["accessToken"]}
    users = 50
    start = threading.Barrier(users)

    def worker(_):
        durations, errors = [], 0
        with requests.Session() as client:
            start.wait(timeout=20)
            begin = time.monotonic()
            for offset in range(0, args.seconds, 2):
                time.sleep(max(0, begin + offset - time.monotonic()))
                t = time.monotonic()
                try:
                    r = client.get(api + "/contracts?page=1&size=20", headers=headers, timeout=10)
                    if not r.ok or r.json()["code"] != 0:
                        errors += 1
                except (requests.RequestException, ValueError, KeyError):
                    errors += 1
                durations.append(time.monotonic() - t)
            time.sleep(max(0, begin + args.seconds - time.monotonic()))
        return durations, errors

    with concurrent.futures.ThreadPoolExecutor(users) as pool:
        results = list(pool.map(worker, range(users)))
    samples = sorted(d for durations, _ in results for d in durations)
    error_count = sum(e for _, e in results)
    p95 = samples[math.ceil(len(samples) * .95) - 1]
    print(f"users={users} seconds={args.seconds} requests={len(samples)} errors={error_count} "
          f"mean={statistics.mean(samples):.4f}s p95={p95:.4f}s max={max(samples):.4f}s")
    assert p95 <= 2 and error_count / len(samples) <= .001


if __name__ == "__main__":
    run()
