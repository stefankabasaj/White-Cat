"""Bounded local-only read and tenant-isolation smoke; not a capacity benchmark."""
import json
import math
import statistics
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import Request, urlopen
from uuid import uuid4
from endurance import run as run_endurance

BASE = "http://localhost:3000"
STAGES = ((4, 24), (12, 72), (4, 24))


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


def workspace():
    suffix = uuid4().hex[:10]
    session = request("/api/auth/register", body={
        "email": f"load-{suffix}@example.test",
        "password": "local-load-smoke-password",
        "fullName": "Load Tester",
        "organizationName": f"Load Workspace {suffix}",
    })
    token = session["accessToken"]
    project = request("/api/projects", token, {"name": f"Project {suffix}", "status": "ACTIVE"})
    request("/api/crm/companies", token, {"name": f"Client {suffix}", "type": "CLIENT"})
    return token, project["id"]


def main():
    workspaces = [workspace(), workspace()]
    endpoints = ["/api/dashboard/summary", "/api/crm/deals/board", "/api/projects", "/api/tasks"]

    def read(index):
        token, project_id = workspaces[(index // len(endpoints)) % len(workspaces)]
        path = endpoints[index % len(endpoints)]
        start = time.perf_counter()
        result = request(path, token)
        if path.endswith("/summary"):
            assert result["empty"] is False
            assert result["counts"]["clients"] == 1
            assert result["counts"]["activeProjects"] == 1
        elif path.endswith("/board"):
            assert all(column["dealCount"] == 0 for column in result)
        elif path.endswith("/projects"):
            assert result["totalItems"] == 1
            assert [item["id"] for item in result["items"]] == [project_id]
        else:
            assert result["totalItems"] == 0
        return (time.perf_counter() - start) * 1000

    report = []
    for workers, count in STAGES:
        start = time.perf_counter()
        with ThreadPoolExecutor(max_workers=workers) as executor:
            durations = sorted(executor.map(read, range(count)))
        elapsed = time.perf_counter() - start
        stage = {
            "concurrency": workers, "requests": count, "successful": len(durations),
            "median_ms": round(statistics.median(durations), 2),
            "p95_ms": round(durations[math.ceil(.95 * count) - 1], 2),
            "max_ms": round(durations[-1], 2),
            "requests_per_second": round(count / elapsed, 2),
        }
        report.append(stage)
        print(json.dumps(stage), flush=True)
    Path("test-results").mkdir(exist_ok=True)
    Path("test-results/load-report.json").write_text(json.dumps(report, indent=2) + "\n")
    run_endurance(read, [], ["backend", "frontend", "postgres", "redis"])


if __name__ == "__main__":
    main()
