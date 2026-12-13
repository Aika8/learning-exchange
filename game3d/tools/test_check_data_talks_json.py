"""AUTO-20261212-16: a broken data/talks.json is one problem line, not a traceback that stops the data check."""
import importlib.util
import os
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("check_data", os.path.join(os.path.dirname(__file__), "check_data.py"))
check_data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_data)


class TalksJsonTest(unittest.TestCase):
    def load(self, text):
        check_data.problems.clear()
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "talks.json"
            path.write_text(text, encoding="utf-8")
            data = check_data.load_talks(path)
        found = list(check_data.problems)
        check_data.problems.clear()
        return data, found

    def test_invalid_json_is_a_problem_with_its_line(self):
        data, found = self.load('{\n  "talks": {\n    "t": ,\n  }\n}\n')
        self.assertIsNone(data)
        self.assertEqual(len(found), 1)
        self.assertTrue(found[0].startswith("data/talks.json: not valid JSON (line 3"), found)

    def test_a_list_is_not_talks(self):
        self.assertEqual(self.load("[]"), (None, ["data/talks.json: not an object"]))

    def test_valid_talks_load(self):
        self.assertEqual(self.load('{"talks": {}, "cast": {}}'), ({"talks": {}, "cast": {}}, []))


if __name__ == "__main__":
    unittest.main()
