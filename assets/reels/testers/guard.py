"""Refuses a run that could take the reels workflow past its daily GitHub Actions minutes.

Used = the time of every job of every run of this workflow (no other) that fell in the last 24 hours (failed, cancelled and re-run
attempts too). The run is allowed only if used + the worst case of the mode asked for is within the limit.
If the API cannot be read, it refuses.

    python guard.py --self-test
    python guard.py          (env: MODE, REEL, SHAPE, GITHUB_REPOSITORY, GITHUB_RUN_ID, GH_TOKEN)
"""
import datetime as dt
import json
import os
import pathlib
import re
import sys
import urllib.request

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[2]
DAY = dt.timedelta(hours=24)
# A run can be re-run up to 30 days after it was created, so runs that old can still hold minutes of today.
LOOKBACK = dt.timedelta(days=35)


def when(s):
    return dt.datetime.fromisoformat(s.replace("Z", "+00:00"))


def used_seconds(jobs, now):
    total = 0.0
    for j in jobs:
        if j.get("conclusion") == "skipped" or not j.get("started_at"):
            continue
        end = when(j["completed_at"]) if j.get("completed_at") else now
        total += max(0.0, (min(end, now) - max(when(j["started_at"]), now - DAY)).total_seconds())
    return total


def decide(used_s, worst_min, limit_min):
    return used_s + worst_min * 60 <= limit_min * 60


def get(url, token):
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def pages(url, key, token):
    page = 1
    while True:
        items = get(f"{url}&per_page=100&page={page}", token)[key]
        yield from items
        if len(items) < 100:
            return
        page += 1


def timeouts(workflow):
    """job name -> timeout-minutes, read from the workflow so limits.json cannot understate it."""
    out, job = {}, None
    for line in workflow.split("\njobs:\n", 1)[1].splitlines():
        if m := re.match(r"  ([a-z-]+):\s*$", line):
            job = m.group(1)
        elif m := re.match(r"    timeout-minutes: (\d+)", line):
            out[job] = int(m.group(1))
    return out


SHAPES = [{"shape": "9x16", "w": 1080, "h": 1920}, {"shape": "3x4", "w": 1080, "h": 1440}, {"shape": "16x9", "w": 1920, "h": 1080}]


def shapes(shape):
    return [s for s in SHAPES if shape in ("all", s["shape"])]


def jobs_of(limits, mode, shape):
    """The jobs a run would really start, with their timeouts: a render of one shape has one render job."""
    keep = {f"render ({s['shape']})" for s in shapes(shape)}
    return {n: m for n, m in limits["modes"][mode].items() if not n.startswith("render (") or n in keep}


def self_test():
    now = when("2026-01-02T00:00:00Z")
    job = lambda a, b, c="success": {"started_at": a, "completed_at": b, "conclusion": c}
    assert used_seconds([job("2026-01-01T12:00:00Z", "2026-01-01T12:10:00Z", "failure")], now) == 600
    assert used_seconds([job("2025-12-31T23:00:00Z", "2026-01-01T00:05:00Z", "cancelled")], now) == 300  # only the part in the window
    assert used_seconds([job("2026-01-01T12:00:00Z", "2026-01-01T12:10:00Z", "skipped")], now) == 0
    assert used_seconds([job("2026-01-01T23:59:00Z", None, None)], now) == 60  # still running
    assert decide(48 * 60, 12, 60) and not decide(48 * 60 + 1, 12, 60)
    assert not decide(3600, 12, 60)
    limits = json.loads((HERE / "limits.json").read_text())
    real = timeouts((ROOT / limits["workflow"]).read_text())
    for mode, jobs in limits["modes"].items():
        for name, minutes in jobs.items():
            assert real[name.split(" ")[0]] == minutes, f"limits.json says {name} takes {minutes} in {mode}, the workflow says {real[name.split(' ')[0]]}"
    assert sum(jobs_of(limits, "render", "9x16").values()) == 22 and sum(jobs_of(limits, "render", "all").values()) == 50
    assert [s["shape"] for s in shapes("3x4")] == ["3x4"]
    print("guard self-test passed. Over the limit: used 49.0, worst 12, limit 60 ->", "allowed" if decide(49 * 60, 12, 60) else "REFUSED")


def main():
    limits = json.loads((HERE / "limits.json").read_text())
    mode, reel = os.environ["MODE"], os.environ["REEL"]
    if mode == "render" and reel not in ("a", "b"):
        sys.exit("guard: render takes one reel at a time, a or b.")
    shape = os.environ.get("SHAPE") or "all"
    if not shapes(shape):
        sys.exit(f"guard: no shape {shape}.")
    worst, limit = sum(jobs_of(limits, mode, shape).values()), limits["daily_minutes"]
    repo, token = os.environ["GITHUB_REPOSITORY"], os.environ["GH_TOKEN"]
    api = f"https://api.github.com/repos/{repo}/actions"
    now = dt.datetime.now(dt.timezone.utc)
    try:
        workflow = get(f"{api}/runs/{os.environ['GITHUB_RUN_ID']}", token)["workflow_id"]
        runs = list(pages(f"{api}/workflows/{workflow}/runs?created=%3E%3D{(now - LOOKBACK):%Y-%m-%d}", "workflow_runs", token))
        jobs = [j for run in runs for j in pages(f"{api}/runs/{run['id']}/jobs?filter=all", "jobs", token)]
    except Exception as e:  # any failure to count means no run
        sys.exit(f"guard: could not read the minutes already used ({e}). Refusing.")
    used = used_seconds(jobs, now)
    left = limit - used / 60
    report = f"Actions minutes, last 24 h: used {used / 60:.1f} / limit {limit} / left {left:.1f}. This {mode} run can take up to {worst}."
    print(report)
    if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
        pathlib.Path(summary).open("a").write(report + "\n")
    if not decide(used, worst, limit):
        sys.exit(f"guard: refused. {worst} minutes would not fit in the {left:.1f} left of {limit}. Try again later.")
    if output := os.environ.get("GITHUB_OUTPUT"):
        pathlib.Path(output).open("a").write(f"shapes={json.dumps(shapes(shape))}\n")


if __name__ == "__main__":
    self_test() if "--self-test" in sys.argv else main()
