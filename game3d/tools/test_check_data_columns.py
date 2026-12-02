"""AUTO-20261201-1: every row of a game3d catalogue has as many cells as its `keys,…` header."""
import importlib.util
import io
import os
import unittest

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)


def problems(text):
    return check_data.column_problems("i18n/x.csv", check_data.numbered_rows(io.StringIO(text)))


class ColumnProblems(unittest.TestCase):
    def test_a_good_table_has_no_problems(self):
        self.assertEqual([], problems("keys,ru,en\nHI,Привет,Hi\nBYE,Пока,Bye\n"))

    def test_a_row_with_an_extra_cell_is_reported(self):
        self.assertEqual(["i18n/x.csv:3: 4 cells, header has 3"],
                         problems("keys,ru,en\nHI,Привет,Hi\nOPEN,E — Биржа, которая не закрывается,E — the Exchange\n"))

    def test_a_row_with_a_missing_cell_is_reported(self):
        self.assertEqual(["i18n/x.csv:2: 2 cells, header has 3"], problems("keys,ru,en\nHI,Привет\nBYE,Пока,Bye\n"))

    def test_a_quoted_cell_with_a_comma_is_fine(self):
        self.assertEqual([], problems('keys,ru,en\nOPEN,"E — Биржа, которая не закрывается",E — the Exchange\n'))

    def test_empty_lines_are_skipped(self):
        self.assertEqual([], problems("keys,ru,en\n\nHI,Привет,Hi\n\n"))

    def test_lines_are_counted_past_a_cell_that_spans_lines(self):
        self.assertEqual(["i18n/x.csv:4: 4 cells, header has 3"],
                         problems('keys,ru,en\nLONG,"две\nстроки",two lines\nBAD,а,б,c\n'))

    def test_the_wider_header_of_amber_is_its_own_width(self):
        self.assertEqual(["i18n/x.csv:2: 3 cells, header has 4"], problems("keys,fr,ru,en\nB,Bonjour,Здравствуйте\n"))


if __name__ == "__main__":
    unittest.main()
