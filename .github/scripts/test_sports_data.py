import datetime
import json
import pathlib
import tempfile
import unittest

import sports_data

CATALOG = pathlib.Path(__file__).parents[2] / "composeApp/src/commonMain/kotlin/com/nuvio/app/features/livetv/sports/SportsCatalog.kt"
NOW = datetime.datetime(2026, 12, 25, 2, 0, tzinfo=datetime.timezone.utc)  # Still the 24th in New York.
NFL = ("football/nfl", "football/nfl", "")


class SportsDataTest(unittest.TestCase):
    def test_reads_the_apps_leagues(self):
        found = sports_data.leagues(CATALOG.read_text("utf-8"))
        self.assertIn(NFL, found)
        self.assertIn(("football/college-football", "football/college-football", "&groups=80"), found)
        self.assertTrue(all("$" not in path and not path.startswith(sports_data.OTHER_FEEDS) for _, path, _ in found))
        self.assertGreater(len(found), 150)

    def test_only_old_days_are_asked_for_again(self):
        with tempfile.TemporaryDirectory() as folder:
            folder = pathlib.Path(folder)
            asked = []
            fetch = lambda path, query, day: asked.append(day) or '{"events":[]}'
            sports_data.refresh(NFL, folder, NOW, fetch)
            self.assertEqual(["20261223", "20261224", "20261225"], asked[:3])
            self.assertEqual(9, len(asked))
            asked.clear()
            sports_data.refresh(NFL, folder, NOW + datetime.timedelta(minutes=20), fetch)
            self.assertEqual(["20261224"], asked)

    def test_a_failed_day_keeps_its_last_copy(self):
        def broken(*_):
            raise OSError("down")
        with tempfile.TemporaryDirectory() as folder:
            folder = pathlib.Path(folder)
            sports_data.refresh(NFL, folder, NOW, lambda *_: "{}")
            _, problem = sports_data.refresh(NFL, folder, NOW + datetime.timedelta(hours=2), broken)
            self.assertIn("down", problem)
            days = json.loads((folder / "football_nfl.json").read_text())["days"]
            self.assertEqual(9, len(days))


if __name__ == "__main__":
    unittest.main()
