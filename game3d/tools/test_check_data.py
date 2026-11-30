"""LE-040: the talk checks of check_data.py on small inline fixtures."""
import importlib.util
import io
import os
import unittest

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)


def table(text):
    return check_data.read_catalogue(io.StringIO(text))


TALK = table("keys,ru,en\nWHO_A,А,A\nHI,Привет,Hi\n")
AMBER = table("keys,fr,ru,en\nAMB_WHO_B,Bé,Б,B\nBONJOUR,Bonjour,Здравствуйте,Hello\n")


def data(line, speak=None, cast="a", mood=None):
    panel = {"shot": "close", "cast": [cast], "lines": [line]}
    if mood:
        panel["mood"] = mood
    talk = {"pages": [{"panels": [panel]}]}
    if speak:
        talk["speak"] = speak
    return {"cast": {"a": {"name": "WHO_A"}, "b": {"name": "AMB_WHO_B"}}, "talks": {"t": talk}}


def problems(d, talk=TALK, amber=AMBER):
    return check_data.talk_problems(d, talk, amber)


class TalkLinesTest(unittest.TestCase):
    def test_whole_talks_pass(self):
        self.assertEqual(problems(data(["a", "HI", "happy"])), [])
        self.assertEqual(problems(data(["b", "BONJOUR", "sly"], speak="fr", cast="b")), [])

    def test_a_key_missing_from_talk_csv(self):
        self.assertEqual(problems(data(["a", "BYE"])), ["BYE: not in i18n/talk.csv"])

    def test_a_key_only_in_amber_csv_is_not_enough_for_a_plain_talk(self):
        self.assertEqual(problems(data(["a", "BONJOUR"])), ["BONJOUR: not in i18n/talk.csv"])

    def test_an_empty_ru_or_en(self):
        self.assertEqual(problems(data(["a", "HI"]), talk=table("keys,ru,en\nWHO_A,А,A\nHI,,Hi\n")),
                         ["HI: no ru text in i18n/talk.csv"])
        self.assertEqual(problems(data(["a", "HI"]), talk=table("keys,ru,en\nWHO_A,А,A\nHI,Привет\n")),
                         ["HI: no en text in i18n/talk.csv"])

    def test_the_name_of_who_is_shown_is_checked(self):
        self.assertEqual(problems(data(["a", "HI"]), talk=table("keys,ru,en\nHI,Привет,Hi\n")),
                         ["WHO_A: not in i18n/talk.csv"])


class EmotionTest(unittest.TestCase):
    def test_every_portrait_emotion_is_allowed(self):
        for emotion in ["neutral", "happy", "surprised", "sly", "worried", "angry"]:
            self.assertEqual(problems(data(["a", "HI", emotion])), [], emotion)

    def test_a_line_emotion_without_a_portrait(self):
        self.assertEqual(problems(data(["a", "HI", "sleepy"])), ["talks.json: t: no portrait for the emotion sleepy"])

    def test_a_mood_without_a_portrait(self):
        self.assertEqual(problems(data(["a", "HI"], mood={"a": "bored"})),
                         ["talks.json: t: no portrait for the emotion bored"])


class AmberTest(unittest.TestCase):
    def test_a_french_line_missing_from_amber_csv(self):
        self.assertEqual(problems(data(["b", "HI"], speak="fr", cast="b")), ["HI: not in i18n/amber.csv"])

    def test_a_french_line_without_its_french(self):
        amber = table("keys,fr,ru,en\nAMB_WHO_B,Bé,Б,B\nBONJOUR,,Здравствуйте,Hello\n")
        self.assertEqual(problems(data(["b", "BONJOUR"], speak="fr", cast="b"), amber=amber),
                         ["BONJOUR: no fr text in i18n/amber.csv"])

    def test_a_french_line_without_a_gloss(self):
        amber = table("keys,fr,ru,en\nAMB_WHO_B,Bé,Б,B\nBONJOUR,Bonjour,,\n")
        self.assertEqual(problems(data(["b", "BONJOUR"], speak="fr", cast="b"), amber=amber),
                         ["BONJOUR: no ru text in i18n/amber.csv", "BONJOUR: no en text in i18n/amber.csv"])

    def test_a_french_caption_is_checked_too(self):
        d = data(["b", "BONJOUR"], speak="fr", cast="b")
        d["talks"]["t"]["pages"][0]["panels"][0]["caption"] = "AMB_C"
        self.assertEqual(problems(d), ["AMB_C: not in i18n/amber.csv"])


if __name__ == "__main__":
    unittest.main()
