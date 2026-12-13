"""LE-226: a catalogue CSV has whole rows and unique, non-empty keys (check_data.csv_problems on a file path)."""
import importlib.util
import os
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)


class CsvProblems(unittest.TestCase):
    def problems(self, text):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "x.csv")
            with open(path, "w", encoding="utf-8", newline="") as f:
                f.write(text)
            return check_data.csv_problems(path, "x.csv")

    def test_a_good_table_has_no_problems(self):
        self.assertEqual([], self.problems("keys,ru,en\nHI,Привет,Hi\nBYE,Пока,Bye\n"))

    def test_a_short_row_is_reported(self):
        self.assertEqual(["x.csv:2: 2 cells, header has 3"], self.problems("keys,ru,en\nHI,Привет\nBYE,Пока,Bye\n"))

    def test_a_long_row_is_reported(self):
        self.assertEqual(["x.csv:2: 4 cells, header has 3"],
                         self.problems("keys,ru,en\nOPEN,Биржа, открыта,Exchange\n"))

    def test_a_duplicate_key_is_reported_with_the_first_line(self):
        self.assertEqual(["x.csv:4: key HI already on line 2"],
                         self.problems("keys,ru,en\nHI,Привет,Hi\nBYE,Пока,Bye\nHI,Здравствуй,Hello\n"))

    def test_an_empty_key_is_reported(self):
        self.assertEqual(["x.csv:3: empty key"], self.problems("keys,ru,en\nHI,Привет,Hi\n,Пока,Bye\n"))

    def test_a_quoted_comma_is_fine(self):
        self.assertEqual([], self.problems('keys,ru,en\nOPEN,"Биржа, которая не закрывается",Exchange\n'))

    def test_the_real_catalogues_are_whole(self):
        for path in check_data.CATALOGUES:
            with self.subTest(path=str(path)):
                self.assertTrue(path.is_file())
                self.assertEqual([], check_data.csv_problems(path))


if __name__ == "__main__":
    unittest.main()
