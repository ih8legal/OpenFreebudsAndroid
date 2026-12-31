#!/usr/bin/env python3
"""Generate the Kotlin device profiles from upstream's Python drivers.

Upstream (melianmiko/OpenFreebuds) describes every supported model as a small class in
`openfreebuds/driver/huawei/driver/per_model/`: a list of handler constructors with keyword arguments,
plus a name -> driver table in `openfreebuds/driver/constants.py`. The Kotlin port keeps the same shape,
so the profiles can be translated mechanically. This script reads the upstream sources (never executes
them), translates every driver it fully understands, and writes `GeneratedProfiles.kt`.

A driver it does not fully understand (a handler or option that is not in the tables below, an odd
statement in the class body, ...) is NOT generated and is reported as "needs port". It must then be ported
by hand into `ManualProfiles.kt` and its class name added to `manual_profiles.txt`; until then the check
(and the sync pull request that carries it) fails, so an unsupported device is never merged silently.

Nothing from upstream is copied into the output as free text: every value is validated against a
whitelist or a strict pattern first (identifiers, numbers, booleans, known preset and gesture names,
hex strings), because the generated file is compiled into the app.

Usage:
  gen_profiles.py --git-ref <sha|ref> [--write] [--check] [--report FILE] [--github-output FILE]
  gen_profiles.py --dir <upstream checkout> ...

  --write   rewrite GeneratedProfiles.kt
  --check   exit 1 if the file on disk differs from the output, or if any driver still needs a port
  --report  write a Markdown summary (for the pull request body)
"""
from __future__ import annotations

import argparse
import ast
import dataclasses
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "app/src/main/kotlin/io/github/ih8legal/openfreebuds/device/GeneratedProfiles.kt"
MANUAL_LIST = pathlib.Path(__file__).with_name("manual_profiles.txt")
DEFERRED_LIST = pathlib.Path(__file__).with_name("deferred_upstream.txt")

CONSTANTS_PY = "openfreebuds/driver/constants.py"
PER_MODEL_DIR = "openfreebuds/driver/huawei/driver/per_model"
BASE_CLASS = "OfbDriverHuaweiGeneric"
DEFAULT_PORT = 16  # upstream's generic SPP default

# Stable ids and titles of profiles that existed before the generator (ids are stored in the user's
# settings when they pick a profile by hand, and titles are shown in that picker). New drivers get an id
# derived from their file name and a title from the class docstring or the first device name.
ID_OVERRIDES: dict[str, str] = {}
TITLE_OVERRIDES = {
    "buds_4i": "HUAWEI FreeBuds 4i / HONOR Earbuds 2",
    "buds_pro_3": "HUAWEI FreeBuds Pro 3 / Pro 4",
    "buds_se_4": "HUAWEI FreeBuds SE 4 ANC",
}

# Preset names the app has a label for (ui/Labels.kt presetLabel).
KNOWN_PRESETS = {
    "default", "hardbass", "treble", "voices", "voice", "symphony", "movie", "podcast", "game", "sport",
    "tchaikovsky_balance", "tchaikovsky_concert", "adaptive_eq",
}
# Gesture option names the app has a label for (ui/Labels.kt optionRes).
KNOWN_TAP_OPTIONS = {
    "tap_action_off", "tap_action_pause", "tap_action_next", "tap_action_prev", "tap_action_assistant",
    "tap_action_switch_anc", "tap_action_answer", "tap_action_vol_up", "tap_action_vol_down",
    "tap_action_change_volume", "tap_action_switch_device", "tap_action_reject",
}

CAMEL_PREFIX = {"freebuds": "freeBuds", "freeclip": "freeClip", "freelace": "freeLace"}


class Unmapped(Exception):
    """Something in a driver has no Kotlin counterpart yet."""


# ----------------------------------------------------------------------------------------------
# Reading the upstream sources
# ----------------------------------------------------------------------------------------------
class GitSource:
    def __init__(self, ref: str):
        self.ref = ref

    def read(self, path: str) -> str:
        return subprocess.run(["git", "show", f"{self.ref}:{path}"], check=True, capture_output=True, text=True, cwd=ROOT).stdout

    def listdir(self, path: str) -> list[str]:
        out = subprocess.run(["git", "ls-tree", "--name-only", self.ref, path.rstrip("/") + "/"], check=True, capture_output=True, text=True, cwd=ROOT).stdout
        return sorted(pathlib.PurePosixPath(p).name for p in out.splitlines())


class DirSource:
    def __init__(self, root: str):
        self.root = pathlib.Path(root)

    def read(self, path: str) -> str:
        return (self.root / path).read_text(encoding="utf-8")

    def listdir(self, path: str) -> list[str]:
        return sorted(p.name for p in (self.root / path).iterdir())


# ----------------------------------------------------------------------------------------------
# Evaluating the few expression shapes drivers use
# ----------------------------------------------------------------------------------------------
class Hex(str):
    """A bytes literal, kept as lowercase hex."""


def evaluate(node: ast.AST, consts: dict):
    if isinstance(node, ast.Constant):
        return node.value
    if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.USub) and isinstance(node.operand, ast.Constant):
        return -node.operand.value
    if isinstance(node, ast.Name) and node.id in consts:
        return consts[node.id]
    if isinstance(node, ast.Dict):
        return {evaluate(k, consts): evaluate(v, consts) for k, v in zip(node.keys, node.values)}
    if isinstance(node, (ast.List, ast.Tuple)):
        return [evaluate(e, consts) for e in node.elts]
    if (
        isinstance(node, ast.Call)
        and isinstance(node.func, ast.Attribute)
        and node.func.attr == "fromhex"
        and isinstance(node.func.value, ast.Name)
        and node.func.value.id == "bytes"
        and len(node.args) == 1
        and isinstance(node.args[0], ast.Constant)
        and isinstance(node.args[0].value, str)
    ):
        return Hex(bytes.fromhex(node.args[0].value).hex())
    raise Unmapped(f"expression at line {getattr(node, 'lineno', '?')} is not understood")


def kotlin_bool(value) -> str:
    if not isinstance(value, bool):
        raise Unmapped(f"expected True or False, got {value!r}")
    return "true" if value else "false"


def kotlin_int_map(mapping, allowed_values: set[str] | None, what: str, prefix: str = "") -> str:
    """`linkedMapOf(1 to "a", ...)` from a {int: str} dict, validating the values."""
    if not isinstance(mapping, dict) or not mapping:
        raise Unmapped(f"{what} must be a non-empty dict")
    parts = []
    for key, value in mapping.items():
        if isinstance(key, bool) or not isinstance(key, int) or not -128 <= key <= 255:
            raise Unmapped(f"{what}: bad key {key!r}")
        if not isinstance(value, str) or (allowed_values is not None and value not in allowed_values):
            raise Unmapped(f"{what}: {value!r} has no label in the app yet")
        if not re.fullmatch(r"[a-z0-9_]+", value):
            raise Unmapped(f"{what}: odd name {value!r}")
        parts.append(f'{key} to "{value}"')
    return "linkedMapOf(" + ", ".join(parts) + ")"


# ----------------------------------------------------------------------------------------------
# Handler table: upstream class -> (Kotlin expression, accepted keyword arguments)
# ----------------------------------------------------------------------------------------------
Kw = dict  # python keyword -> evaluated value


def simple(kotlin: str):
    def build(kw: Kw) -> str:
        if kw:
            raise Unmapped(f"{kotlin}: options {sorted(kw)} are not supported")
        return f"{kotlin}()"

    return build


def with_flags(kotlin: str, flags: dict[str, str]):
    """Handler whose options are all booleans: {python name: kotlin name}."""

    def build(kw: Kw) -> str:
        unknown = sorted(set(kw) - set(flags))
        if unknown:
            raise Unmapped(f"{kotlin}: options {unknown} are not supported")
        return f"{kotlin}(" + ", ".join(f"{flags[k]} = {kotlin_bool(v)}" for k, v in kw.items()) + ")"

    return build


def tap(function: str):
    flags = {"w_in_call": "inCall", "w_known_only": "knownOnly", "w_linked": "linked"}

    def build(kw: Kw) -> str:
        unknown = sorted(set(kw) - set(flags) - {"options_map"})
        if unknown:
            raise Unmapped(f"{function}: options {unknown} are not supported")
        args = [f"{flags[k]} = {kotlin_bool(v)}" for k, v in kw.items() if k in flags]
        if "options_map" in kw:
            args.append("optionsMap = " + kotlin_int_map(kw["options_map"], KNOWN_TAP_OPTIONS, "options_map"))
        return f"{function}(" + ", ".join(args) + ")"

    return build


def equalizer(kw: Kw) -> str:
    supported = {
        "w_presets", "w_custom", "w_fake_built_in", "wo_read", "w_custom_rows", "w_custom_max_count",
        "w_hide_custom_labels", "w_raw_packets",
    }
    unknown = sorted(set(kw) - supported)
    if unknown:
        raise Unmapped(f"EqualizerHandler: options {unknown} are not supported")
    args = []
    if "w_presets" in kw:
        args.append("presets = " + kotlin_int_map(kw["w_presets"], KNOWN_PRESETS, "w_presets"))
    for py, kt in (("w_custom", "custom"), ("w_fake_built_in", "fakeBuiltIn"), ("wo_read", "noRead")):
        if py in kw:
            args.append(f"{kt} = {kotlin_bool(kw[py])}")
    for py, kt in (("w_custom_rows", "customRows"), ("w_custom_max_count", "customMax")):
        if py in kw:
            if isinstance(kw[py], bool) or not isinstance(kw[py], int) or not 0 < kw[py] < 100:
                raise Unmapped(f"{py} must be a small number")
            args.append(f"{kt} = {kw[py]}")
    if "w_hide_custom_labels" in kw:
        labels = kw["w_hide_custom_labels"]
        if not isinstance(labels, list) or not all(isinstance(x, str) and re.fullmatch(r"[A-Za-z0-9 .\-]{1,32}", x) for x in labels):
            raise Unmapped("w_hide_custom_labels must be a list of plain names")
        if labels:
            args.append("hideLabels = listOf(" + ", ".join(f'"{x}"' for x in labels) + ")")
    if "w_raw_packets" in kw:
        packets = kw["w_raw_packets"]
        if not isinstance(packets, dict) or not packets:
            raise Unmapped("w_raw_packets must be a non-empty dict")
        parts = []
        for key, frame in packets.items():
            if isinstance(key, bool) or not isinstance(key, int) or not 0 <= key <= 255:
                raise Unmapped(f"w_raw_packets: bad key {key!r}")
            if not isinstance(frame, Hex):
                raise Unmapped("w_raw_packets: values must be bytes.fromhex(...) literals")
            check_frame(bytes.fromhex(frame))
            parts.append(f'{key} to "{frame}"')
        args.append("rawPresets = mapOf(" + ", ".join(parts) + ")")
    return "EqualizerHandler(" + ", ".join(args) + ")"


def check_frame(frame: bytes) -> None:
    """A complete Huawei SPP frame: 5A, length, 00, command, parameters, CRC."""
    if len(frame) < 8 or frame[0] != 0x5A or frame[3] != 0 or int.from_bytes(frame[1:3], "big") != len(frame) - 5:
        raise Unmapped("w_raw_packets: value is not a complete Huawei frame")


# Pinch gestures configured through HuaweiPinchSpec(prop_prefix, gesture_type, scene, options, ...).
# prop_prefix -> (left ActionId, right ActionId or None); the app has a label for each of these.
PINCH_PREFIXES = {
    "pinch_call_once": ("PINCH_CALL_ONCE", None),
    "pinch_call_twice": ("PINCH_CALL_TWICE", None),
    "pinch_hold": ("PINCH_HOLD_LEFT", "PINCH_HOLD_RIGHT"),
}


def pinch_ext(element: ast.Call, consts: dict) -> str:
    if element.keywords or len(element.args) != 1 or not isinstance(element.args[0], ast.List) or not element.args[0].elts:
        raise Unmapped("OfbHuaweiActionPinchExtHandler expects one list of HuaweiPinchSpec(...)")
    specs = []
    for spec in element.args[0].elts:
        if not (isinstance(spec, ast.Call) and getattr(spec.func, "id", "") == "HuaweiPinchSpec" and len(spec.args) == 4):
            raise Unmapped(f"pinch spec at line {spec.lineno} is not HuaweiPinchSpec(prefix, type, scene, options, ...)")
        prefix, gesture, scene, options = (evaluate(a, consts) for a in spec.args)
        kw = {k.arg: evaluate(k.value, consts) for k in spec.keywords}
        unknown = sorted(set(kw) - {"shared", "w_right"})
        if unknown:
            raise Unmapped(f"HuaweiPinchSpec: options {unknown} are not supported")
        if prefix not in PINCH_PREFIXES:
            raise Unmapped(f"pinch gesture {prefix!r} has no label in the app yet")
        for name, value in (("gesture type", gesture), ("scene", scene)):
            if isinstance(value, bool) or not isinstance(value, int) or not 0 <= value <= 255:
                raise Unmapped(f"pinch {name} must be a byte")
        shared = kotlin_bool(kw.get("shared", False))
        left, right = PINCH_PREFIXES[prefix]
        if right is not None and not kw.get("w_right", True):
            right = None
        if right is not None and shared == "true":
            raise Unmapped("a shared pinch gesture has a single setting")
        specs.append(
            f"PinchSpec(left = ActionId.{left}, right = {'ActionId.' + right if right else 'null'}, "
            f"gestureType = {gesture}, scene = {scene}, options = {kotlin_int_map(options, KNOWN_TAP_OPTIONS, 'pinch options')}, shared = {shared})"
        )
    return "PinchExtHandler(listOf(" + ", ".join(specs) + "))"


SPECIAL = {"OfbHuaweiActionPinchExtHandler": pinch_ext}

HANDLERS = {
    "OfbHuaweiLogsHandler": simple("DropLogsHandler"),
    "OfbHuaweiInfoHandler": simple("InfoHandler"),
    "OfbHuaweiStateInEarHandler": with_flags("InEarHandler", {"w_read": "read", "w_in_case": "inCase"}),
    "OfbHuaweiBatteryHandler": with_flags("BatteryHandler", {"w_tws": "tws"}),
    "OfbHuaweiAncHandler": with_flags(
        "AncHandler",
        {
            "w_cancel_lvl": "cancelLevels", "w_cancel_dynamic": "dynamic", "w_voice_boost": "voiceBoost",
            "w_awareness_adaptive": "adaptiveAwareness",
        }
    ),
    "OfbHuaweiAncLegacyChangeHandler": simple("AncLegacyChangeHandler"),
    "OfbHuaweiActionDoubleTapHandler": tap("doubleTap"),
    "OfbHuaweiActionTripleTapHandler": tap("tripleTap"),
    "OfbHuaweiActionLongTapSplitHandler": with_flags(
        "LongTapSplitHandler",
        {
            "w_left": "left", "w_right": "right", "w_in_call": "inCall", "w_anc": "anc",
            "w_extra_options": "extraOptions", "w_assistant": "assistant",
            "w_reject_call": "rejectCall",
        },
    ),
    "OfbHuaweiActionLongTapHandler": simple("LongTapLegacyHandler"),
    "OfbHuaweiActionsPowerButtonHandler": simple("PowerButtonHandler"),
    "OfbHuaweiActionSwipeGestureHandler": simple("SwipeHandler"),
    "OfbHuaweiPinchGestureHandler": simple("PinchHandler"),
    "OfbHuaweiConfigAutoPauseHandler": simple("AutoPauseHandler"),
    "OfnHuaweiSoundQualityPreferenceHandler": simple("SoundQualityHandler"),
    "OfbHuaweiLowLatencyPreferenceHandler": simple("LowLatencyHandler"),
    "OfbHuaweiVoiceLanguageHandler": simple("VoiceLanguageHandler"),
    "OfbHuaweiDualConnectHandler": with_flags("DualConnectHandler", {"w_auto_connect": "autoConnect"}),
    "OfbHuaweiEqualizerPresetHandler": equalizer,
}


# ----------------------------------------------------------------------------------------------
# Parsing a driver class
# ----------------------------------------------------------------------------------------------
@dataclasses.dataclass
class Driver:
    class_name: str
    module: str  # file stem, e.g. buds_7
    doc_title: str | None
    port: int = DEFAULT_PORT
    delay_ms: int = 0
    handlers: list[str] = dataclasses.field(default_factory=list)  # Kotlin expressions, in order
    problems: list[str] = dataclasses.field(default_factory=list)
    names: list[str] = dataclasses.field(default_factory=list)  # Bluetooth names, filled in later
    manual: bool = False
    deferred: str | None = None  # reason, when the whole device is deliberately not in the app yet
    skipped: list[str] = dataclasses.field(default_factory=list)  # deferred handlers left out of this driver

    @property
    def ok(self) -> bool:
        return not self.problems

    @property
    def profile_id(self) -> str:
        if self.module in ID_OVERRIDES:
            return ID_OVERRIDES[self.module]
        stem = self.module
        if stem.startswith("buds_"):
            stem = "free" + stem
        elif stem == "free_clip_2":
            stem = "freeclip_2"
        elif stem.startswith("lace_pro"):
            stem = "free" + stem
        return stem

    @property
    def property_name(self) -> str:
        first, *rest = self.profile_id.split("_")
        return CAMEL_PREFIX.get(first, first) + "".join(part[:1].upper() + part[1:] for part in rest)

    @property
    def title(self) -> str:
        if self.module in TITLE_OVERRIDES:
            return TITLE_OVERRIDES[self.module]
        return self.doc_title or (self.names[0] if self.names else self.class_name)


def parse_driver(node: ast.ClassDef, module: str, consts: dict) -> Driver:
    doc = ast.get_docstring(node)
    title = next((line.strip() for line in (doc or "").splitlines() if line.strip()), None)
    if title:
        title = re.sub(r"\s*\(.*?\)\s*$", "", title)  # "HONOR Earbuds S2 (SCT-T10)" -> model name only
    driver = Driver(node.name, module, title)
    try:
        if not any(isinstance(b, ast.Name) and b.id == BASE_CLASS for b in node.bases):
            raise Unmapped(f"does not extend {BASE_CLASS}")
        init = None
        for item in node.body:
            if isinstance(item, ast.FunctionDef) and item.name == "__init__":
                init = item
            elif isinstance(item, ast.Expr) and isinstance(item.value, ast.Constant):
                continue
            else:
                raise Unmapped(f"class body line {item.lineno} is not understood")
        if init is None:
            raise Unmapped("no __init__")
        handlers_seen = False
        for stmt in init.body:
            if isinstance(stmt, ast.Expr) and isinstance(stmt.value, ast.Constant):
                continue
            if (
                isinstance(stmt, ast.Expr)
                and isinstance(stmt.value, ast.Call)
                and isinstance(stmt.value.func, ast.Attribute)
                and stmt.value.func.attr == "__init__"
                and isinstance(stmt.value.func.value, ast.Call)
                and getattr(stmt.value.func.value.func, "id", "") == "super"
            ):
                continue
            if isinstance(stmt, ast.Assign) and len(stmt.targets) == 1:
                target = stmt.targets[0]
                if isinstance(target, ast.Attribute) and isinstance(target.value, ast.Name) and target.value.id == "self":
                    if target.attr == "_spp_service_port":
                        value = evaluate(stmt.value, consts)
                        if isinstance(value, bool) or not isinstance(value, int) or not 0 < value < 31:
                            raise Unmapped("_spp_service_port must be an RFCOMM channel number")
                        driver.port = value
                        continue
                    if target.attr == "_spp_connect_delay":
                        value = evaluate(stmt.value, consts)
                        if isinstance(value, bool) or not isinstance(value, (int, float)) or not 0 <= value <= 30:
                            raise Unmapped("_spp_connect_delay must be a small number of seconds")
                        driver.delay_ms = int(round(value * 1000))
                        continue
                    if target.attr == "handlers":
                        if not isinstance(stmt.value, ast.List):
                            raise Unmapped("handlers is not a list literal")
                        driver.handlers = translate_handlers(stmt.value, consts, driver.skipped)
                        handlers_seen = True
                        continue
            raise Unmapped(f"statement at line {stmt.lineno} is not understood")
        if not handlers_seen:
            raise Unmapped("no handlers list")
    except Unmapped as problem:
        driver.problems.append(str(problem))
    return driver


def translate_handlers(listing: ast.List, consts: dict, skipped: list[str] | None = None) -> list[str]:
    expressions: list[tuple[str, str]] = []  # (kotlin class, expression)
    deferred_handlers, _ = deferred()
    for element in listing.elts:
        if not (isinstance(element, ast.Call) and isinstance(element.func, ast.Name)):
            raise Unmapped(f"handler at line {element.lineno} is not a plain constructor call")
        name = element.func.id
        if name in deferred_handlers and name not in HANDLERS and name not in SPECIAL:
            # A whole feature the app does not have yet: the device still works without it.
            if skipped is not None and name not in skipped:
                skipped.append(name)
            continue
        if name in SPECIAL:
            expressions.append((name, SPECIAL[name](element, consts)))
            continue
        if name not in HANDLERS:
            raise Unmapped(f"handler {name} (line {element.lineno}) has no Kotlin counterpart yet")
        if element.args:
            raise Unmapped(f"{name}: positional arguments are not supported")
        kw = {}
        for keyword in element.keywords:
            if keyword.arg is None:
                raise Unmapped(f"{name}: ** arguments are not supported")
            kw[keyword.arg] = evaluate(keyword.value, consts)
        expression = HANDLERS[name](kw)
        expressions.append((name, expression))

    # Upstream lists some handlers twice. Identical repeats add nothing (keep the first); two handlers of
    # the same kind with different settings, e.g. an equalizer with presets and one with custom modes,
    # answer the same commands, and the last one registered wins.
    result: list[tuple[str, str]] = []
    for name, expression in expressions:
        if any(e == expression for _, e in result):
            continue
        result = [(n, e) for n, e in result if n != name or not same_kind_replaced(name)]
        result.append((name, expression))
    return [e for _, e in result]


def same_kind_replaced(name: str) -> bool:
    return name == "OfbHuaweiEqualizerPresetHandler"


# ----------------------------------------------------------------------------------------------
# Whole upstream tree
# ----------------------------------------------------------------------------------------------
def load(source) -> tuple[list[Driver], dict[str, str], list[str]]:
    """Returns drivers (by file order), device name -> driver class (constants order), warnings."""
    warnings: list[str] = []
    drivers: dict[str, Driver] = {}
    for filename in source.listdir(PER_MODEL_DIR):
        if not filename.endswith(".py") or filename == "__init__.py":
            continue
        module = filename[:-3]
        tree = ast.parse(source.read(f"{PER_MODEL_DIR}/{filename}"))
        consts: dict = {}
        for node in tree.body:
            if isinstance(node, ast.Assign) and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name):
                try:
                    consts[node.targets[0].id] = evaluate(node.value, consts)
                except Unmapped:
                    pass
        for node in tree.body:
            if isinstance(node, ast.ClassDef):
                drivers[node.name] = parse_driver(node, module, consts)

    names: dict[str, str] = {}
    tree = ast.parse(source.read(CONSTANTS_PY))
    table = None
    for node in tree.body:
        if isinstance(node, ast.Assign) and any(isinstance(t, ast.Name) and t.id == "DEVICE_TO_DRIVER_MAP" for t in node.targets):
            table = node.value
    if not isinstance(table, ast.Dict):
        raise SystemExit("DEVICE_TO_DRIVER_MAP not found in upstream constants.py")
    for key, value in zip(table.keys, table.values):
        if not (isinstance(key, ast.Constant) and isinstance(key.value, str) and isinstance(value, ast.Name)):
            raise SystemExit(f"unexpected entry in DEVICE_TO_DRIVER_MAP at line {key.lineno}")
        if value.id in drivers:
            names[key.value] = value.id
        else:
            warnings.append(f"{key.value!r} -> {value.id}: not a Huawei per-model driver, skipped")
    for name, cls in names.items():
        drivers[cls].names.append(name)
    manual = manual_classes()
    _, deferred_devices = deferred()
    for driver in drivers.values():
        driver.manual = driver.class_name in manual
        if driver.class_name in deferred_devices:
            driver.deferred = deferred_devices[driver.class_name]
            driver.problems.clear()  # not needed until it is ported
    ordered = [d for d in drivers.values() if d.names]  # drivers no device name points at are not usable
    return ordered, names, warnings


def deferred() -> tuple[dict[str, str], dict[str, str]]:
    """Upstream handlers / devices the app deliberately does not have yet: ({handler: reason}, {device: reason}).

    Lines look like `handler OfbHuaweiSpatialAudioHandler  # reason` or `device OfbDriverSomething  # reason`.
    """
    handlers: dict[str, str] = {}
    devices: dict[str, str] = {}
    if not DEFERRED_LIST.exists():
        return handlers, devices
    for line in DEFERRED_LIST.read_text().splitlines():
        body, _, reason = line.partition("#")
        parts = body.split()
        if not parts:
            continue
        if len(parts) != 2 or parts[0] not in ("handler", "device") or not re.fullmatch(r"[A-Za-z0-9_]+", parts[1]):
            raise SystemExit(f"deferred_upstream.txt: cannot read the line {line!r}")
        (handlers if parts[0] == "handler" else devices)[parts[1]] = reason.strip() or "not ported yet"
    return handlers, devices


def manual_classes() -> set[str]:
    if not MANUAL_LIST.exists():
        return set()
    return {line.split("#")[0].strip() for line in MANUAL_LIST.read_text().splitlines() if line.split("#")[0].strip()}


# ----------------------------------------------------------------------------------------------
# Output
# ----------------------------------------------------------------------------------------------
def kotlin_string(text: str) -> str:
    if not re.fullmatch(r"[A-Za-z0-9 ./()+\-]+|[^\x00-\x1f\"\\$]+", text):
        raise Unmapped(f"name {text!r} has unexpected characters")
    return '"' + text + '"'


def render(drivers: list[Driver], names: dict[str, str]) -> str:
    generated = [d for d in drivers if d.ok and not d.manual and not d.deferred]
    out = [
        "// GENERATED by .github/scripts/gen_profiles.py from the drivers in melianmiko/OpenFreebuds",
        "// (openfreebuds/driver/huawei/driver/per_model and openfreebuds/driver/constants.py).",
        "// Do not edit by hand: the weekly upstream sync regenerates this file. A model the script cannot",
        "// translate is ported by hand in ManualProfiles.kt instead.",
        "package io.github.ih8legal.openfreebuds.device",
        "",
        "internal object GeneratedProfiles {",
    ]
    for d in generated:
        extra = f", connectDelayMs = {d.delay_ms}" if d.delay_ms else ""
        out.append(f'    val {d.property_name} =')
        out.append(f'        DeviceProfile("{d.profile_id}", {kotlin_string(d.title)}, {d.port}{extra}) {{')
        out.append("            listOf(")
        out.extend(f"                {expression}," for expression in d.handlers)
        out.append("            )")
        out.append("        }")
        out.append("")
    out.append("    /** Models upstream documents that the app does not support yet (see deferred_upstream.txt). */")
    out.append("    val deferredTitles: List<String> =")
    out.append("        listOf(")
    for d in drivers:
        if d.deferred:
            for title in dict.fromkeys(d.names):
                out.append(f"            {kotlin_string(title)},")
    out.append("        )")
    out.append("")
    out.append("    /** Bluetooth device names, in upstream's order. */")
    out.append("    val byName: Map<String, DeviceProfile> =")
    out.append("        linkedMapOf(")
    by_class = {d.class_name: d for d in generated}
    for name, cls in names.items():
        if cls in by_class:
            out.append(f"            {kotlin_string(name)} to {by_class[cls].property_name},")
    out.append("        )")
    out.append("}")
    return "\n".join(out) + "\n"


def report(drivers: list[Driver], warnings: list[str]) -> str:
    lines = ["### Device profiles", ""]
    broken = [d for d in drivers if not d.ok and not d.manual and not d.deferred]
    manual = [d for d in drivers if d.manual]
    generated = [d for d in drivers if d.ok and not d.manual and not d.deferred]
    postponed = [d for d in drivers if d.deferred]
    lines.append(f"Generated from upstream's drivers: {len(generated)} profile(s).")
    if manual:
        lines.append("Ported by hand (listed in `manual_profiles.txt`): " + ", ".join(f"`{d.class_name}`" for d in manual) + ".")
    lines.append("")
    if postponed:
        lines.append("**Not in the app yet** (listed in `deferred_upstream.txt`, shown as unsupported until ported):")
        lines.append("")
        lines += [f"- `{d.class_name}` ({', '.join(d.names)}): {d.deferred}" for d in postponed]
        lines.append("")
    left_out = {name: [d for d in drivers if name in d.skipped] for name in sorted({n for d in drivers for n in d.skipped})}
    if left_out:
        reasons = deferred()[0]
        lines.append("**Features left out for now** (the devices work without them; see `deferred_upstream.txt`):")
        lines.append("")
        lines += [f"- `{name}` ({reasons.get(name, 'not ported yet')}): " + ", ".join(f"`{d.class_name}`" for d in users)
                  for name, users in left_out.items()]
        lines.append("")
    if broken:
        lines.append("**Needs a manual port** (the generator cannot translate these, so they are missing from the app until ported):")
        lines.append("")
        for d in broken:
            lines.append(f"- `{d.class_name}` ({', '.join(d.names)}): " + "; ".join(d.problems))
        lines += [
            "",
            "Port each into `ManualProfiles.kt`, add its class name to `.github/scripts/manual_profiles.txt`, "
            "and teach the generator the missing handler/option if it is a general one.",
            "",
        ]
    else:
        lines += ["Every upstream driver is translated or listed in `deferred_upstream.txt`, so the generated profiles are complete.", ""]
    for w in warnings:
        lines.append(f"- note: {w}")
    return "\n".join(lines).rstrip() + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    where = parser.add_mutually_exclusive_group(required=True)
    where.add_argument("--git-ref")
    where.add_argument("--dir")
    parser.add_argument("--write", action="store_true")
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--report")
    parser.add_argument("--github-output")
    args = parser.parse_args()

    source = GitSource(args.git_ref) if args.git_ref else DirSource(args.dir)
    drivers, names, warnings = load(source)
    text = render(drivers, names)
    summary = report(drivers, warnings)
    broken = [d for d in drivers if not d.ok and not d.manual and not d.deferred]

    if args.report:
        pathlib.Path(args.report).write_text(summary)
    if args.github_output:
        with open(args.github_output, "a") as handle:
            handle.write(f"profiles_complete={'false' if broken else 'true'}\n")
    if args.write:
        OUTPUT.write_text(text)
    print(summary)

    status = 0
    if args.check:
        current = OUTPUT.read_text() if OUTPUT.exists() else ""
        if current != text:
            print(f"{OUTPUT.relative_to(ROOT)} is out of date; run gen_profiles.py --write.", file=sys.stderr)
            status = 1
        if broken:
            print("Some upstream drivers still need a manual port (see above).", file=sys.stderr)
            status = 1
    return status


if __name__ == "__main__":
    sys.exit(main())
