import calendar
import copy
import datetime as dt
import json
from pathlib import Path
import tempfile
import unittest
import update

SEED = Path(__file__).with_name("seed.json").read_text()
EXPECTED = json.loads(SEED)["years"]["2027"]


def rows():
    yield [(0, "Stock Connect 2027")]
    for month in range(1, 13):
        days = [d for d in calendar.Calendar().itermonthdates(2027, month)
                if d.month == month and d.weekday() < 5]
        columns = list(enumerate(days, start=5))
        yield [(0, calendar.month_abbr[month])] + [(x, str(d.day)) for x, d in columns]
        yield [(x, d.strftime("%a")) for x, d in columns]
        for label, key in [("Hong Kong", "HK"), ("Shanghai & Shenzhen", "CN"),
                           ("Northbound Trading", None), ("Southbound Trading", "HK_CONNECT")]:
            row = list(enumerate(label.split()))
            for x, d in columns:
                if key and d.isoformat() in EXPECTED[key]["closed"]:
                    row.append((x, "Closed" if key=="HK_CONNECT" else "Holiday"))
                if key and d.isoformat() in EXPECTED[key]["short"]:
                    row.extend([(x-.2, "Half"), (x+.2, "Day")])
            yield row


class UpdateTest(unittest.TestCase):
    def test_hkex(self):
        self.assertEqual(update.parse_hkex(2027,rows()), {k:v for k,v in EXPECTED.items() if k!="US"})
        with self.assertRaises(ValueError):
            update.parse_hkex(2027,list(rows())[:-6])
        with self.assertRaises(ValueError):
            update.parse_hkex(2028,rows())

    def test_us(self):
        us = EXPECTED["US"]
        nas = ny = ""
        for key, dates in us.items():
            for day in dates:
                d = dt.date.fromisoformat(day)
                status = "Closed" if key=="closed" else "1:00 p.m. ET"
                nas += f'<tr><td>Event</td><td>{d:%B %d, %Y}</td><td>{status}</td></tr>'
                if key=="closed":
                    ny += f'<tr><td>Event</td><td>{d:%A, %B %d}<sup>3</sup></td></tr>'
        ny = '<tr><th>Holiday</th><th>2027</th></tr>'+ny
        ny += 'Each market will close early at 1:00 p.m. (1:15 p.m. for eligible options) on November 26, 2027.'
        self.assertEqual(update.nasdaq(2027,nas.encode()),us)
        self.assertEqual(update.nyse(2027,ny.encode()),us)
        with self.assertRaises(ValueError):
            update.nasdaq(2027,b"Access Denied")

    def test_update(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)/"calendar.json"
            seed = json.loads(SEED)
            del seed["years"]["2027"]
            path.write_text(json.dumps(seed))
            today = dt.date(2026,12,29)
            def fetch(year):
                return json.loads(SEED)["years"][str(year)]
            update.refresh(path,today,fetch)
            out = json.loads(path.read_text())
            self.assertEqual(out["years"]["2027"],EXPECTED)
            self.assertEqual(out["revision"],2)
            update.refresh(path,today,fetch)
            self.assertEqual(json.loads(path.read_text()),out)
            broken = copy.deepcopy(EXPECTED)
            broken["HK_CONNECT"]["closed"].remove("2027-02-05")
            with self.assertRaises(ValueError):
                update.refresh(path,today,lambda y:broken)
            self.assertEqual(json.loads(path.read_text()),out)
            with self.assertRaises(OSError):
                update.refresh(path,today,lambda y:(_ for _ in ()).throw(OSError()))
            self.assertEqual(json.loads(path.read_text()),out)


if __name__ == "__main__":
    unittest.main()
