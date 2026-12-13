"""LE-238: no goal hint in a game3d catalogue names an instrument, by its id or by its lore name."""
import importlib.util
import io
import os
import unittest

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)

IDS = ["FORGE-SPARK", "IDX-SPARK", "SILK-SPARK"]


def problems(text):
    return check_data.goal_hint_problems("i18n/x.csv", check_data.numbered_rows(io.StringIO(text)), IDS)


class GoalHintProblems(unittest.TestCase):
    def test_a_hint_with_an_instrument_id_fails(self):
        self.assertEqual(["i18n/x.csv:2: GOAL_BUY: the en goal names an instrument: SILK-SPARK"],
                         problems("keys,ru,en\nGOAL_BUY,Купи шёлк,Buy SILK-SPARK now\n"))

    def test_provisions_pass(self):
        self.assertEqual([], problems("keys,ru,en\nGOAL_BUY_PROVISIONS,Купи провизию,Buy provisions\n"))

    def test_a_lore_name_fails_in_any_language_and_case(self):
        got = problems("keys,ru,en\nGOAL_X,Возьми корзину Бабушки Ветлы,Take Grandma VETLA'S BASKET\n")
        self.assertEqual(2, len(got))
        self.assertIn("the ru goal names an instrument: 'корзину Бабушки Ветлы' (IDX-SPARK)", got[0])
        self.assertIn("the en goal names an instrument: \"VETLA'S BASKET\" (IDX-SPARK)", got[1])

    def test_each_instrument_has_its_lore_names(self):
        self.assertEqual(1, len(problems("keys,ru,en\nGOAL_S,Продай ветряной шёлк,Sell\n")))
        self.assertEqual(1, len(problems("keys,ru,en\nGOAL_F,Купи акции Кузни,Buy\n")))
        self.assertEqual(1, len(problems("keys,ru,en\nGOAL_F,Купи,Buy Forge shares\n")))
        self.assertEqual(1, len(problems("keys,fr,ru,en\nGOAL_I,Achète le panier de Vetla,Купи,Buy\n")))

    def test_the_forge_and_silk_reach_as_places_pass(self):
        self.assertEqual([], problems("keys,ru,en\nGOAL_HEAR,Кузня скоро отчитается,The Forge reports soon\n"
                                      "GOAL_POST,На шёлковом рынке Шёлкового Плёса,At the silk market of Silk Reach\n"))

    def test_only_goal_rows_are_checked(self):
        self.assertEqual([], problems("keys,ru,en\nCHR_BASKET,Корзина Бабушки Ветлы,Grandma Vetla's basket SILK-SPARK\n"))

    def test_the_scripts_name_the_three_instruments(self):
        self.assertTrue(set(IDS) <= set(check_data.instrument_ids()))


if __name__ == "__main__":
    unittest.main()
