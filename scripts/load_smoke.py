"""Bounded local-only concurrent read check; not a capacity benchmark."""
import json
import statistics
import time
from concurrent.futures import ThreadPoolExecutor
from urllib.request import Request, urlopen
from uuid import uuid4

BASE = "http://localhost:3000"
REQUESTS = 60
WORKERS = 4


def request(path, token=None, body=None):
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode()
    with urlopen(Request(BASE + path, headers=headers, data=data), timeout=15) as response:
        return json.load(response)


def main():
    suffix = uuid4().hex[:10]
    session = request("/api/auth/register", body={
        "email": f"load-{suffix}@example.test",
        "password": "local-load-smoke-password",
        "fullName": "Load Tester",
        "organizationName": f"Load Workspace {suffix}",
    })
    token = session["accessToken"]
    endpoints = ["/api/dashboard/summary", "/api/crm/deals/board", "/api/projects", "/api/tasks"]

    def read(index):
        path = endpoints[index % len(endpoints)]
        start = time.perf_counter()
        result = request(path, token)
        if path.endswith("/summary"):
            assert result["empty"] is True
        elif path.endswith("/board"):
            assert all(column["dealCount"] == 0 for column in result)
        else:
            assert result["totalItems"] == 0
        return (time.perf_counter() - start) * 1000

    with ThreadPoolExecutor(max_workers=WORKERS) as executor:
        durations = sorted(executor.map(read, range(REQUESTS)))
    p95 = durations[int(0.95 * (len(durations) - 1))]
    print(f"{len(durations)} successful reads; concurrency={WORKERS}; median={statistics.median(durations):.1f} ms; p95={p95:.1f} ms")


if __name__ == "__main__":
    main()
