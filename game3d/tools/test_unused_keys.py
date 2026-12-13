"""LE-229: unused_keys.py on a tiny temporary tree."""
import importlib.util
import io
import os
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("unused_keys", os.path.join(os.path.dirname(__file__), "unused_keys.py"))
unused_keys = importlib.util.module_from_spec(spec)
spec.loader.exec_module(unused_keys)


def write(root, rel, text):
    path = os.path.join(root, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


class UnusedKeysTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        root = self.root = self.tmp.name
        write(root, "i18n/strings.csv",
              "keys,ru,en\nUSED_KEY,Да,Yes\nDEAD_KEY,Нет,No\nERR_FUNDS,Мало,Short\nSHARED_KEY,Общий,Shared\n")
        write(root, "scripts/ui/panel.gd", 'func _ready():\n\ttext = tr("USED_KEY")\n\terr = tr("ERR_" + code)\n')
        write(root, "shared/locale.gd", "const K := 'SHARED_KEY'\n")
        write(root, "tests/unit/test_x.gd", 'var k := "DEAD_KEY"  # tests do not count\n')

    def tearDown(self):
        self.tmp.cleanup()

    def test_only_the_dead_key_is_unused(self):
        self.assertEqual(unused_keys.unused_keys(self.root, prefixes=("ERR_",)), ["DEAD_KEY"])

    def test_without_the_prefix_the_runtime_key_is_unused(self):
        self.assertEqual(unused_keys.unused_keys(self.root, prefixes=()), ["DEAD_KEY", "ERR_FUNDS"])

    def test_a_key_inside_a_longer_word_is_not_used(self):
        write(self.root, "scripts/other.gd", 'var k := "DEAD_KEY_LONGER"\nvar j := DEAD_KEY\n')
        self.assertEqual(unused_keys.unused_keys(self.root, prefixes=("ERR_",)), ["DEAD_KEY"])

    def test_main_prints_the_count_then_the_keys_and_exits_0(self):
        out = io.StringIO()
        self.assertEqual(unused_keys.main(self.root, out), 0)
        self.assertEqual(out.getvalue().splitlines(), ["unused keys: 1", "DEAD_KEY"])


if __name__ == "__main__":
    unittest.main()
