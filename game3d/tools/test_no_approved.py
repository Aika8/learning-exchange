"""LE-390: no ru or en string in either game client says a plan or trade is "approved" (lesson A7)."""
import csv
import os
import unittest

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
FILES = [
    os.path.join(ROOT, "game3d", "i18n", "strings.csv"),
    os.path.join(ROOT, "game", "i18n", "strings.csv"),
]


def offending(path, column, stem):
    with open(path, encoding="utf-8", newline="") as f:
        return [row["keys"] for row in csv.DictReader(f) if stem in (row.get(column) or "").lower()]


class NoApprovedTest(unittest.TestCase):
    def test_no_russian_cell_says_odobr(self):
        for path in FILES:
            with self.subTest(path=path):
                self.assertEqual([], offending(path, "ru", "одобр"))

    def test_no_english_cell_says_approve(self):
        for path in FILES:
            with self.subTest(path=path):
                self.assertEqual([], offending(path, "en", "approv"))

    def test_mara_ok_still_exists(self):
        with open(FILES[0], encoding="utf-8", newline="") as f:
            self.assertIn("MARA_OK", [row["keys"] for row in csv.DictReader(f)])


if __name__ == "__main__":
    unittest.main()
