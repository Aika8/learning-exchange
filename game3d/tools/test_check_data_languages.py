"""LE-227: in the game3d catalogues English and French have no Cyrillic, and Russian is not left in English."""
import importlib.util
import io
import os
import unittest

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)


def problems(text):
    return check_data.language_problems("i18n/x.csv", *check_data.read_catalogue(io.StringIO(text)))


class LanguageProblems(unittest.TestCase):
    def test_good_rows_have_no_problems(self):
        self.assertEqual([], problems("keys,ru,en\nHI,Привет,Hi\nSAIL,E — отплыть,E — sail\n"))

    def test_cyrillic_in_english_is_reported(self):
        self.assertEqual(["i18n/x.csv: HI: Cyrillic in the en text"], problems("keys,ru,en\nHI,Привет,Привет\n"))

    def test_one_cyrillic_letter_hidden_in_english_is_reported(self):
        # "Сoin" with a Cyrillic С looks the same as the Latin word
        self.assertEqual(["i18n/x.csv: COIN: Cyrillic in the en text"], problems("keys,ru,en\nCOIN,Монета,Сoin\n"))

    def test_english_left_in_russian_is_reported(self):
        self.assertEqual(["i18n/x.csv: HI: the ru text has no Cyrillic — left untranslated?"],
                         problems("keys,ru,en\nHI,Hello,Hello\n"))

    def test_russian_without_letters_is_fine(self):
        self.assertEqual([], problems("keys,ru,en\nPCT,%s %,%s %\nNUM,42 — 7,42 — 7\nEMPTY,,\n"))

    def test_cyrillic_in_french_is_reported(self):
        self.assertEqual(["i18n/x.csv: AMB: Cyrillic in the fr text"],
                         problems("keys,fr,ru,en\nAMB,Утёс,Утёс,Cliff\nOK,La banque,Банк,The bank\n"))

    def test_allowlisted_keys_are_exempt_from_both_rules(self):
        self.assertEqual([], problems("keys,ru,en\nLANG_RU,Русский,Русский\nLANG_EN,English,English\n"))

    def test_russian_with_only_slots_is_fine(self):
        # the slots are stripped with the PLACEHOLDER placeholders() uses: a lone {name} or %d has no letters left
        self.assertEqual([], problems("keys,ru,en\nEPS,{eps},{eps}\nN,%d — %s,%d — %s\nP,100%%,100%%\n"))

    def test_latin_letters_around_a_slot_still_count_in_russian(self):
        self.assertEqual(["i18n/x.csv: W: the ru text has no Cyrillic — left untranslated?"],
                         problems("keys,ru,en\nW,{who} wins,{who} wins\n"))

    def test_yo_in_english_is_reported(self):
        self.assertEqual(["i18n/x.csv: YO: Cyrillic in the en text"], problems("keys,ru,en\nYO,ёж,ё\n"))


if __name__ == "__main__":
    unittest.main()
