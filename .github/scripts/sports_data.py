#!/usr/bin/env python3
"""Keep a copy of ESPN's public scoreboards for phones ESPN turns away (many VPN addresses get
HTTP 403). The app reads one file per league, "espn/<league>.json":
{"days": {"yyyyMMdd": {"fetchedAt": <epoch ms>, "raw": "<the scoreboard, as ESPN sent it>"}}}

The leagues come from the app's own list, so the two never differ.
"""
import argparse
import concurrent.futures
import datetime
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.request
from zoneinfo import ZoneInfo

ESPN = "https://site.api.espn.com/apis/site/v2/sports/"
# The app has other feeds for these.
OTHER_FEEDS = ("cricket/", "hockeytech/", "milb/")
MINUTE = 60_000


def leagues(kotlin):
    """[(path, query)] of every ESPN league in SportsCatalog.kt."""
    found = []
    for block in re.split(r"(?=\bLeague\()", kotlin)[1:]:
        strings = re.findall(r'"([^"]*)"', re.split(r"\b(?:guideWords|kind|regions|minutes)\s*=", block)[0])
        if len(strings) < 4 or "/" not in strings[3] or "$" in strings[3] or strings[3].startswith(OTHER_FEEDS):
            continue
        query = re.search(r'espnQuery\s*=\s*"([^"]*)"', block)
        found.append((strings[0], strings[3], query.group(1) if query else ""))
    # Leagues listed through the soc("eng.1", …) and rug("180659", …) helpers.
    for helper, sport in (("soc", "soccer"), ("rug", "rugby")):
        found += [(f"{sport}/{name}",) * 2 + ("",) for name in re.findall(rf'(?m)^\s*{helper}\("([^"$]+)"', kotlin)]
    return list(dict.fromkeys(found))


def file_name(league_id):
    return re.sub(r"[^a-zA-Z0-9]+", "_", league_id) + ".json"


def max_age(offset):
    """How old a day may get before it is asked for again, by its distance from today."""
    return 0 if offset == 0 else 60 * MINUTE if offset in (-1, 1) else 6 * 60 * MINUTE


def wanted_days(now):
    today = now.astimezone(ZoneInfo("America/New_York")).date()
    return {(today + datetime.timedelta(days=n)).strftime("%Y%m%d"): n for n in range(-1, 8)}


def ask(path, query, day):
    request = urllib.request.Request(
        f"{ESPN}{path}/scoreboard?dates={day}&limit=1000{query}", headers={"Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=25) as answer:
        raw = json.load(answer)
    if "events" not in raw:
        raise ValueError("no events in the answer")
    return json.dumps(raw, separators=(",", ":"), ensure_ascii=False)


def refresh(league, folder, now, fetch=ask):
    """Bring one league's file up to date. Returns (days asked for, the first problem)."""
    league_id, path, query = league
    target = folder / file_name(league_id)
    try:
        old = json.loads(target.read_text("utf-8"))["days"]
    except (OSError, ValueError, KeyError):
        old = {}
    now_ms = int(now.timestamp() * 1000)
    days, asked, problem = {}, 0, None
    for day, offset in wanted_days(now).items():
        kept = old.get(day)
        if kept and now_ms - kept["fetchedAt"] < max_age(offset):
            days[day] = kept
            continue
        try:
            asked += 1
            days[day] = {"fetchedAt": now_ms, "raw": fetch(path, query, day)}
        except (OSError, ValueError) as error:
            problem = problem or f"{league_id} {day}: {error}"
            if kept:
                days[day] = kept
            if isinstance(error, urllib.error.HTTPError) and error.code in (403, 404, 429):
                days.update({d: old[d] for d in wanted_days(now) if d in old and d not in days})
                break
    if days:
        folder.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps({"days": days}, separators=(",", ":"), ensure_ascii=False), "utf-8")
    return asked, problem


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", type=pathlib.Path, required=True)
    parser.add_argument("--out", type=pathlib.Path, required=True)
    options = parser.parse_args()
    wanted = leagues(options.catalog.read_text("utf-8"))
    if len(wanted) < 20:
        sys.exit(f"Only {len(wanted)} leagues read from {options.catalog}: has its layout changed?")
    now = datetime.datetime.now(datetime.timezone.utc)
    started = time.time()
    folder = options.out / "espn"
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        results = list(pool.map(lambda league: refresh(league, folder, now), wanted))
    problems = [problem for _, problem in results if problem]
    print(f"{len(wanted)} leagues, {sum(asked for asked, _ in results)} requests, "
          f"{len(problems)} leagues with a problem, {time.time() - started:.0f} s")
    print("\n".join(problems[:20]))
    if len(problems) > len(wanted) / 2:
        sys.exit("Most leagues failed; nothing is published.")


if __name__ == "__main__":
    main()
