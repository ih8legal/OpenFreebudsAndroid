"""Tests for gen_profiles.py. Run: python3 -m unittest discover -s .github/scripts"""
import pathlib
import sys
import tempfile
import textwrap
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import gen_profiles as gp  # noqa: E402

HEADER = "from openfreebuds.driver.huawei.driver.generic import OfbDriverHuaweiGeneric\nfrom openfreebuds.driver.huawei.handler import *\n\n"
FRAME = "5A001D002B490101C902010A050101030AFB141E0A0000E7F60A000403323031C367"


def tree(files: dict[str, str], names: dict[str, str]) -> gp.DirSource:
    root = pathlib.Path(tempfile.mkdtemp())
    per_model = root / gp.PER_MODEL_DIR
    per_model.mkdir(parents=True)
    for name, body in files.items():
        (per_model / f"{name}.py").write_text(HEADER + textwrap.dedent(body))
    constants = "DEVICE_TO_DRIVER_MAP = {\n" + "".join(f'    "{k}": {v},\n' for k, v in names.items()) + "}\n"
    (root / gp.CONSTANTS_PY).parent.mkdir(parents=True, exist_ok=True)
    (root / gp.CONSTANTS_PY).write_text(constants)
    return gp.DirSource(str(root))


def driver(body: str, name="HUAWEI Test 1"):
    source = tree({"buds_9": "class OfbDriverTest(OfbDriverHuaweiGeneric):\n    '''HUAWEI Test 1'''\n    def __init__(self, address):\n        super().__init__(address)\n" + textwrap.indent(textwrap.dedent(body), "        ")},
                  {name: "OfbDriverTest"})
    drivers, names, warnings = gp.load(source)
    return drivers[0], drivers, names


class Translation(unittest.TestCase):
    def test_translates_handlers_options_port_and_delay(self):
        d, *_ = driver("""
            self._spp_service_port = 1
            self._spp_connect_delay = 2
            self.handlers = [
                OfbHuaweiInfoHandler(),
                OfbHuaweiAncHandler(w_cancel_lvl=True, w_voice_boost=True),
                OfbHuaweiActionDoubleTapHandler(w_in_call=True, w_known_only=True, w_linked=True),
                OfbHuaweiBatteryHandler(w_tws=False),
            ]
        """)
        self.assertTrue(d.ok, d.problems)
        self.assertEqual((d.port, d.delay_ms), (1, 2000))
        self.assertEqual(d.handlers, [
            "InfoHandler()",
            "AncHandler(cancelLevels = true, voiceBoost = true)",
            "doubleTap(inCall = true, knownOnly = true, linked = true)",
            "BatteryHandler(tws = false)",
        ])
        self.assertEqual((d.profile_id, d.property_name), ("freebuds_9", "freeBuds9"))

    def test_default_port_is_upstreams_generic_default(self):
        d, *_ = driver("self.handlers = [OfbHuaweiInfoHandler()]")
        self.assertEqual(d.port, 16)

    def test_duplicates_and_equalizer_last_wins(self):
        d, *_ = driver("""
            self.handlers = [
                OfbHuaweiStateInEarHandler(),
                OfbHuaweiEqualizerPresetHandler(w_presets={1: "default"}),
                OfbHuaweiStateInEarHandler(),
                OfbHuaweiEqualizerPresetHandler(w_custom=True),
            ]
        """)
        self.assertEqual(d.handlers, ["InEarHandler()", "EqualizerHandler(custom = true)"])

    def test_raw_packet_and_hidden_templates(self):
        d, *_ = driver(f"""
            self.handlers = [OfbHuaweiEqualizerPresetHandler(
                w_presets={{5: "default", 0xC9: "symphony"}}, w_custom=True,
                w_hide_custom_labels=["Symphony", "Hi-Fi"],
                w_raw_packets={{0xC9: bytes.fromhex("{FRAME}")}})]
        """)
        self.assertTrue(d.ok, d.problems)
        self.assertEqual(d.handlers, [
            'EqualizerHandler(presets = linkedMapOf(5 to "default", 201 to "symphony"), custom = true, '
            f'hideLabels = listOf("Symphony", "Hi-Fi"), rawPresets = mapOf(201 to "{FRAME.lower()}"))'
        ])

    def test_new_flags_and_pinch_ext(self):
        d, *_ = driver("""
            self.handlers = [
                OfbHuaweiAncHandler(w_cancel_lvl=True, w_voice_boost=True, w_awareness_adaptive=True),
                OfbHuaweiActionLongTapSplitHandler(w_right=True, w_assistant=True),
                OfbHuaweiActionPinchExtHandler([
                    HuaweiPinchSpec("pinch_call_once", 0, 1, {-1: "tap_action_off", 0: "tap_action_answer"}, shared=True),
                    HuaweiPinchSpec("pinch_hold", 3, 0, {-1: "tap_action_off", 5: "tap_action_assistant"}, w_right=True),
                ]),
            ]
        """)
        self.assertTrue(d.ok, d.problems)
        self.assertEqual(d.handlers[:2], [
            "AncHandler(cancelLevels = true, voiceBoost = true, adaptiveAwareness = true)",
            "LongTapSplitHandler(right = true, assistant = true)",
        ])
        self.assertEqual(d.handlers[2],
            'PinchExtHandler(listOf('
            'PinchSpec(left = ActionId.PINCH_CALL_ONCE, right = null, gestureType = 0, scene = 1, '
            'options = linkedMapOf(-1 to "tap_action_off", 0 to "tap_action_answer"), shared = true), '
            'PinchSpec(left = ActionId.PINCH_HOLD_LEFT, right = ActionId.PINCH_HOLD_RIGHT, gestureType = 3, scene = 0, '
            'options = linkedMapOf(-1 to "tap_action_off", 5 to "tap_action_assistant"), shared = false)))')

    def test_tap_options_map_from_module_constant(self):
        source = tree({"buds_9": """
            OPTIONS = {-1: "tap_action_off", 1: "tap_action_pause"}
            class OfbDriverTest(OfbDriverHuaweiGeneric):
                def __init__(self, address):
                    super().__init__(address)
                    self.handlers = [OfbHuaweiActionDoubleTapHandler(options_map=OPTIONS)]
        """}, {"HUAWEI Test 1": "OfbDriverTest"})
        d = gp.load(source)[0][0]
        self.assertEqual(d.handlers, ['doubleTap(optionsMap = linkedMapOf(-1 to "tap_action_off", 1 to "tap_action_pause"))'])

    def test_ids_titles_and_names(self):
        _, drivers, names = driver("self.handlers = [OfbHuaweiInfoHandler()]")
        self.assertEqual(drivers[0].title, "HUAWEI Test 1")
        self.assertEqual(names, {"HUAWEI Test 1": "OfbDriverTest"})
        text = gp.render(drivers, names)
        self.assertIn('DeviceProfile("freebuds_9", "HUAWEI Test 1", 16)', text)
        self.assertIn('"HUAWEI Test 1" to freeBuds9,', text)


class NeedsPort(unittest.TestCase):
    def check(self, body, fragment):
        d, drivers, names = driver(body)
        self.assertFalse(d.ok)
        self.assertIn(fragment, " ".join(d.problems))
        self.assertNotIn("val freeBuds9", gp.render(drivers, names))

    def test_unknown_handler(self):
        self.check("self.handlers = [OfbHuaweiShinyNewHandler()]", "OfbHuaweiShinyNewHandler")

    def test_unknown_option(self):
        self.check("self.handlers = [OfbHuaweiAncHandler(w_hologram=True)]", "w_hologram")

    def test_unknown_equalizer_option(self):
        self.check("self.handlers = [OfbHuaweiEqualizerPresetHandler(w_extra_presets=[(1, 'a', 'b')])]", "w_extra_presets")

    def test_preset_without_label_in_app(self):
        self.check('self.handlers = [OfbHuaweiEqualizerPresetHandler(w_presets={1: "disco"})]', "disco")

    def test_extra_statement(self):
        self.check("self.something_new = 3\nself.handlers = [OfbHuaweiInfoHandler()]", "not understood")

    def test_positional_arguments(self):
        self.check("self.handlers = [OfbHuaweiBatteryHandler(False)]", "positional")

    def test_unknown_pinch_gesture(self):
        self.check('self.handlers = [OfbHuaweiActionPinchExtHandler([HuaweiPinchSpec("pinch_wave", 1, 1, {-1: "tap_action_off"})])]', "pinch_wave")

    def test_non_literal_flag(self):
        self.check("self.handlers = [OfbHuaweiBatteryHandler(w_tws=something())]", "not understood")

    def test_manual_list_marks_driver_as_covered(self):
        d, drivers, names = driver("self.handlers = [OfbHuaweiShinyNewHandler()]")
        d.manual = True
        self.assertIn("OfbDriverTest", gp.report(drivers, []))
        self.assertNotIn("Needs a manual port", gp.report(drivers, []))
        self.assertNotIn("val freeBuds9", gp.render(drivers, names))


class Deferred(unittest.TestCase):
    """deferred_upstream.txt: features and devices left out on purpose, without blocking the sync."""

    def setUp(self):
        self.saved = gp.DEFERRED_LIST
        handle = tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False)
        handle.write("# comment\nhandler OfbHuaweiShinyNewHandler  # needs a screen\ndevice OfbDriverOther # new protocol\n")
        handle.close()
        gp.DEFERRED_LIST = pathlib.Path(handle.name)

    def tearDown(self):
        gp.DEFERRED_LIST = self.saved

    def test_deferred_handler_is_skipped_but_known_ones_stay(self):
        d, drivers, names = driver("self.handlers = [OfbHuaweiInfoHandler(), OfbHuaweiShinyNewHandler()]")
        self.assertTrue(d.ok, d.problems)
        self.assertEqual(d.handlers, ["InfoHandler()"])
        self.assertEqual(d.skipped, ["OfbHuaweiShinyNewHandler"])
        text = gp.report(drivers, [])
        self.assertIn("Features left out for now", text)
        self.assertIn("needs a screen", text)

    def test_an_unlisted_unknown_handler_still_blocks(self):
        d, *_ = driver("self.handlers = [OfbHuaweiOtherNewHandler()]")
        self.assertFalse(d.ok)

    def test_deferred_device_is_listed_and_not_generated(self):
        source = tree({"other": "class OfbDriverOther(OfbDriverHuaweiGeneric):\n    x = 1\n    def __init__(self, a):\n        pass\n"},
                      {"HONOR Other 1": "OfbDriverOther"})
        drivers, names, _ = gp.load(source)
        self.assertEqual(drivers[0].deferred, "new protocol")
        self.assertTrue(drivers[0].ok)
        text = gp.render(drivers, names)
        self.assertIn('"HONOR Other 1",', text.split("deferredTitles")[1].split("byName")[0])
        self.assertNotIn("val other", text)
        self.assertIn("Not in the app yet", gp.report(drivers, []))

    def test_bad_line_is_rejected(self):
        gp.DEFERRED_LIST.write_text("handler\n")
        self.assertRaises(SystemExit, gp.deferred)


class Safety(unittest.TestCase):
    """Upstream text ends up in compiled Kotlin, so nothing unvalidated may pass through."""

    def test_quote_in_preset_name(self):
        self.assertRaises(gp.Unmapped, gp.kotlin_int_map, {1: 'x" + evil() + "'}, None, "p")

    def test_quote_in_title_or_device_name(self):
        for bad in ('a"b', "a\\b", "a$b", "a\nb"):
            self.assertRaises(gp.Unmapped, gp.kotlin_string, bad)
        self.assertEqual(gp.kotlin_string("荣耀Earbuds S2"), '"荣耀Earbuds S2"')

    def test_bad_frames(self):
        self.assertRaises(gp.Unmapped, gp.check_frame, bytes.fromhex("5A0001"))
        self.assertRaises(gp.Unmapped, gp.check_frame, bytes.fromhex(FRAME)[:-1])
        gp.check_frame(bytes.fromhex(FRAME))

    def test_port_range(self):
        d, *_ = driver("self._spp_service_port = 99\nself.handlers = [OfbHuaweiInfoHandler()]")
        self.assertFalse(d.ok)


if __name__ == "__main__":
    unittest.main()
