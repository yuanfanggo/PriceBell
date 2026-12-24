"""Build complete, validated calendar snapshots. Standard Python + poppler-utils."""
import calendar
import datetime as dt
import json
import re
import subprocess
import sys
import urllib.request
import xml.etree.ElementTree as ET
from collections import defaultdict
from html.parser import HTMLParser
from pathlib import Path
from zoneinfo import ZoneInfo

HKEX = ("https://www.hkex.com.hk/-/media/HKEX-Market/Mutual-Market/Stock-Connect/"
        "Reference-Materials/Trading-Hour,-Trading-and-Settlement-Calendar/{}-Calendar_pdf_e.pdf")
NASDAQ = "https://www.nasdaq.com/market-activity/stock-market-holiday-schedule"
NYSE = "https://www.nyse.com/trade/hours-calendars"
MINIMUM = {"CN": 14, "HK": 9, "HK_CONNECT": 18, "US": 8}


def check(ok, label):
    if not ok:
        raise ValueError(label)


def download(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (compatible; PriceBell/1.0)"})
    with urllib.request.urlopen(req, timeout=30) as response:
        body = response.read(6_000_001)
        check(0 < len(body) <= 6_000_000 and response.url.startswith("https://"), "response")
        return body


def empty():
    return {"closed": [], "short": []}


def pdf_rows(pdf):
    check(pdf.startswith(b"%PDF"), "HKEX did not return a PDF")
    xml = subprocess.run(["pdftotext", "-bbox", "-", "-"], input=pdf, check=True,
                         timeout=30, stdout=subprocess.PIPE).stdout
    for page in ET.fromstring(xml).iterfind(".//{*}page"):
        words = sorted(((float(w.get("yMin"))+float(w.get("yMax")))/2,
                        (float(w.get("xMin"))+float(w.get("xMax")))/2, w.text or "")
                       for w in page.iterfind(".//{*}word"))
        row = []
        for y, x, text in words:
            if row and y-top > 3:
                yield sorted(row)
                row = []
            if not row:
                top = y
            row.append((x, text))
        if row:
            yield sorted(row)


def parse_hkex(year, rows):
    # The PDF contains one column per weekday. Associate status text with its
    # nearest column centre; never infer a southbound closure from the HK row.
    rows = list(rows)
    result = {m: empty() for m in ("CN", "HK", "HK_CONNECT")}
    text = lambda r: " ".join(w for _, w in r)
    check(any("Stock Connect" in text(r) and str(year) in text(r) for r in rows), "HKEX year")
    months = []
    for i, header in enumerate(rows):
        name = header[0][1][:3]
        if name not in calendar.month_abbr[1:] or len(header) < 16:
            continue
        month = list(calendar.month_abbr).index(name)
        months.append(month)
        days = [d for d in calendar.Calendar().itermonthdates(year, month)
                if d.month == month and d.weekday() < 5]
        check([int(w) for _, w in header[1:]] == [d.day for d in days], "HKEX missing weekday")
        check([w[:3] for _, w in rows[i+1]] == [d.strftime("%a") for d in days], "weekday drift")
        columns = [x for x, _ in header[1:]]
        gap = min(b-a for a, b in zip(columns, columns[1:]))
        for offset, label, market in [(2, "Hong Kong", "HK"), (3, "Shanghai & Shenzhen", "CN"),
                                      (5, "Southbound Trading", "HK_CONNECT")]:
            row = rows[i+offset]
            check(text(row).startswith(label), "missing "+label)
            cells = defaultdict(str)
            for x, value in row[len(label.split()):]:
                col = min(range(len(days)), key=lambda k: abs(columns[k]-x))
                check(abs(columns[col]-x) < gap*0.48, "HKEX ambiguous column")
                cells[col] += value
            for col, value in sorted(cells.items()):
                check(value in ("Holiday", "Closed", "HalfDay"), "unknown HKEX session")
                result[market]["short" if value == "HalfDay" else "closed"].append(days[col].isoformat())
    check(months == list(range(1, 13)), "HKEX incomplete year")
    return result


class Tables(HTMLParser):
    def __init__(self, raw):
        super().__init__()
        self.rows, self.words, self.row, self.cell = [], [], [], None
        self.feed(raw.decode("utf-8"))

    def handle_starttag(self, tag, attrs):
        if tag == "tr":
            self.row = []
        if tag in ("td", "th"):
            self.cell = []

    def handle_data(self, data):
        if data.strip():
            self.words.append(data.strip())
            if self.cell is not None:
                self.cell.append(data.strip())

    def handle_endtag(self, tag):
        if tag in ("td", "th") and self.cell is not None:
            self.row.append(" ".join(" ".join(self.cell).split()))
            self.cell = None
        if tag == "tr" and self.row:
            self.rows.append(self.row)


def us_check(year, market):
    # The Friday after Thanksgiving always has an early close.
    friday = [dt.date(year, 11, d+1) for d in range(22, 29) if dt.date(year, 11, d).weekday() == 3][0]
    check(friday.isoformat() in market["short"] and
          (friday-dt.timedelta(days=1)).isoformat() in market["closed"], "US Thanksgiving")
    check(9 <= len(market["closed"]) <= 15 and 1 <= len(market["short"]) <= 5, "US coverage")
    return market


def nasdaq(year, raw):
    market = empty()
    for row in Tables(raw).rows:
        if len(row) != 3 or not row[1].endswith(", "+str(year)):
            continue
        day = dt.datetime.strptime(row[1], "%B %d, %Y").date()
        status = row[2].lower().replace(" ", "").replace(".", "")
        check(status in ("closed", "1:00pm", "1:00pmet"), "unknown Nasdaq session")
        market["closed" if status == "closed" else "short"].append(day.isoformat())
    return us_check(year, market)


def nyse(year, raw):
    page = Tables(raw)
    market = empty()
    col = None
    for row in page.rows:
        if row[0].startswith("Holiday") and str(year) in row:
            col = row.index(str(year))
        elif col and len(row) > col:
            day = re.search(r"(?:Mon|Tues|Wednes|Thurs|Fri)day, (\w+ \d{1,2})", row[col])
            if day:
                market["closed"].append(dt.datetime.strptime(day[1]+" "+str(year), "%B %d %Y").date().isoformat())
            if row[0].startswith("Christmas"):
                break
    for line in re.findall(r"close early at 1:00 p\.m\.(?:\s*\([^)]*\))?\s+on\s+([^.]{1,450})", " ".join(page.words), re.I):
        for date in re.findall(r"(?:July|November|December) \d{1,2}, "+str(year), line):
            market["short"].append(dt.datetime.strptime(date, "%B %d, %Y").date().isoformat())
    market["short"] = sorted(set(market["short"]))
    return us_check(year, market)


def validate(year, markets):
    check(markets.keys() == MINIMUM.keys(), "market coverage")
    for name, sessions in markets.items():
        check(set(sessions) == {"closed", "short"}, "session keys")
        closed, half = sessions["closed"], sessions["short"]
        check(MINIMUM[name] <= len(closed) <= 45 and len(half) <= 8, "session count")
        check(not set(closed).intersection(half), "session conflict")
        check((not half if name == "CN" else name == "HK_CONNECT" or half), "short sessions")
        for items in (closed, half):
            check(items == sorted(set(items)), "duplicate or unordered date")
            for value in items:
                day = dt.date.fromisoformat(value)
                check(day.year == year and day.weekday() < 5 and day.isoformat() == value, "date")
        jan = dt.date(year, 1, 1)
        check(jan.weekday() >= 5 or jan.isoformat() in closed, "New Year missing")
    south = markets["HK_CONNECT"]
    for name in ("HK", "CN"):
        check(set(markets[name]["closed"]) <= set(south["closed"]), "southbound open on holiday")
    check(set(markets["HK"]["short"]) <= set(south["short"]+south["closed"]), "southbound afternoon")
    us_check(year, markets["US"])


def collect(year):
    markets = parse_hkex(year, pdf_rows(download(HKEX.format(year))))
    try:
        markets["US"] = nasdaq(year, download(NASDAQ))
    except Exception as exc:
        print("Nasdaq unavailable, checking NYSE:", type(exc).__name__)
        markets["US"] = nyse(year, download(NYSE))
    validate(year, markets)
    return markets


def merge(old, new):
    # Preserve extra closures such as temporary suspensions on the data branch.
    for name in old:
        closed = set(old[name]["closed"]+new[name]["closed"])
        half = set(old[name]["short"]+new[name]["short"])-closed
        new[name] = {"closed": sorted(closed), "short": sorted(half)}
    return new


def refresh(path, today, fetch=collect):
    original = json.loads(path.read_text())
    check(original["schema"] == 1 and type(original["revision"]) is int, "schema")
    years = original["years"]
    year = today.year
    target = year + (today.month == 12)
    for y in range(2026, max(map(int,years))+1):
        validate(y, years[str(y)])
    # Fetch the upcoming calendar first; a December announcement can replace
    # the exchange's previous-year links. Never erase an archived year.
    updated = dict(years)
    for y in range(target, year-1, -1):
        try:
            result = fetch(y)
            validate(y, result)
        except Exception as exc:
            if y > year and today.day < 28 and str(y) not in years:
                print("Next annual publication pending:", type(exc).__name__)
                continue
            if y == year and target > year and str(target) in updated and str(y) in years:
                print("Retaining archived calendar", y, type(exc).__name__)
                continue
            raise
        updated[str(y)] = merge(years.get(str(y), {}), result)
        validate(y, updated[str(y)])
        print("Verified", y, {m: (len(s["closed"]), len(s["short"])) for m,s in result.items()})
    verified = today.strftime("%Y-%m")
    if updated == years and original["verified"] == verified:
        return
    original.update(years=updated, verified=verified, revision=original["revision"]+1)
    payload = json.dumps(original, indent=2)+"\n"
    check(len(payload) <= 128*1024, "calendar size")
    path.write_text(payload)


if __name__ == "__main__":
    refresh(Path(sys.argv[1]), dt.datetime.now(ZoneInfo("Asia/Shanghai")).date())
