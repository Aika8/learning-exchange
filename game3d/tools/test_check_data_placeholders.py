"""LE-228: every text of a catalogue row takes the same slots in every language (%s, %d and {name})."""
import importlib.util
import io
import os
import unittest

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)


def problems(text):
    return check_data.placeholder_problems("i18n/x.csv", check_data.numbered_rows(io.StringIO(text)))


class PlaceholderProblems(unittest.TestCase):
    def test_matching_rows_have_no_problems(self):
        self.assertEqual([], problems("keys,ru,en\nCASH,Деньги: %s,Cash: %s\n"
                                      "EPS,\"Прибыль {eps}, выручка {revenue}\",\"Earnings {eps}, revenue {revenue}\"\n"
                                      "N,%d из %d,%d of %d\n"))

    def test_a_missing_percent_s_is_reported(self):
        self.assertEqual(["i18n/x.csv:2: CASH: en has 0 %s 0 %d, ru has 1 %s 0 %d"],
                         problems("keys,ru,en\nCASH,Деньги: %s,Cash\n"))

    def test_percent_s_and_percent_d_are_not_interchangeable(self):
        self.assertEqual(["i18n/x.csv:2: N: en has 1 %s 0 %d, ru has 0 %s 1 %d"], problems("keys,ru,en\nN,%d шт.,%s pcs\n"))

    def test_a_renamed_named_slot_is_reported(self):
        self.assertEqual(["i18n/x.csv:2: EPS: en has 0 %s 0 %d {epz}, ru has 0 %s 0 %d {eps}"],
                         problems("keys,ru,en\nEPS,Прибыль {eps},Earnings {epz}\n"))

    def test_order_of_named_slots_may_differ(self):
        self.assertEqual([], problems("keys,ru,en\nP,{page} из {pages},{pages} pages; this is {page}\n"))

    def test_a_double_percent_is_a_literal_sign(self):
        self.assertEqual([], problems("keys,ru,en\nFEE,Комиссия 1%% от %s,Fee 1%% of %s\n"))

    def test_every_language_column_is_checked(self):
        self.assertEqual(["i18n/x.csv:2: AMB: en has 0 %s 0 %d, fr has 1 %s 0 %d"],
                         problems("keys,fr,ru,en\nAMB,Bonjour %s,Привет %s,Hello\n"))

    def test_an_empty_text_is_left_to_the_completeness_check(self):
        self.assertEqual([], problems("keys,ru,en\nCASH,Деньги: %s,\n"))

    def test_line_numbers_follow_quoted_multiline_cells(self):
        self.assertEqual(["i18n/x.csv:5: B: en has 0 %s 0 %d, ru has 1 %s 0 %d"],
                         problems('keys,ru,en\nA,"две\nстроки %s","two\nlines %s"\nB,%s,b\n'))


if __name__ == "__main__":
    unittest.main()
