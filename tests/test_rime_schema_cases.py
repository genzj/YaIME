"""Host-only validation tests for data-driven RIME schema cases and verify_rime_schemas.py."""
from __future__ import annotations

import importlib.util
import re
import tomllib
from pathlib import Path
from unittest import mock

REPO_ROOT = Path(__file__).resolve().parent.parent
CASES_DIR = REPO_ROOT / "tests" / "rime_schema" / "cases"
VERIFIER_SCRIPT = REPO_ROOT / "scripts" / "verify_rime_schemas.py"
DEFAULT_CUSTOM = REPO_ROOT / "rime-data" / "yaime-overlay" / "default.custom.yaml"

ALLOWED_TOP_KEYS = {"candidate", "regression", "order", "top_co_present", "user_dict_delete"}

ALLOWED_FIELDS: dict[str, set[str]] = {
    "candidate": {
        "label",
        "schema",
        "keys",
        "expected_text",
        "expected_comment_substr",
        "window",
        "max_rank",
        "verify_commit",
        "note",
    },
    "regression": {
        "label",
        "schema",
        "keys",
        "trailing_backspaces",
        "allowed_leading_syllables",
        "required_single_char",
        "expected_top_text",
        "window",
        "note",
    },
    "order": {
        "label",
        "schema",
        "keys",
        "expected_before",
        "expected_after",
        "window",
        "note",
    },
    "top_co_present": {
        "label",
        "schema",
        "keys",
        "expected_texts",
        "max_rank",
        "window",
        "note",
    },
    "user_dict_delete": {
        "label",
        "schema",
        "keys",
        "select_steps",
        "expected_commit",
        "retype_keys",
        "window",
        "note",
    },
}

REQUIRED_NON_EMPTY_STR: dict[str, tuple[str, ...]] = {
    "candidate": ("schema", "keys", "expected_text"),
    "regression": ("schema", "keys", "required_single_char"),
    "order": ("schema", "keys", "expected_before", "expected_after"),
    "top_co_present": ("schema", "keys"),
    "user_dict_delete": ("schema", "keys", "expected_commit"),
}


def _load_verifier_module():
    spec = importlib.util.spec_from_file_location("verify_rime_schemas", VERIFIER_SCRIPT)
    assert spec is not None and spec.loader is not None
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def _declared_schemas() -> set[str]:
    text = DEFAULT_CUSTOM.read_text(encoding="utf-8")
    return set(re.findall(r"-\s*schema:\s*([A-Za-z0-9_]+)", text))


def test_toml_cases_schema_and_counts() -> None:
    toml_files = sorted(CASES_DIR.glob("*.toml"))
    assert len(toml_files) >= 5
    declared_schemas = _declared_schemas()
    assert declared_schemas == {
        "yaime_pinyin26",
        "yaime_luanxu17",
        "yaime_en_t9",
        "yaime_en_qwerty",
    }

    counts = {k: 0 for k in ALLOWED_TOP_KEYS}
    for path in toml_files:
        data = tomllib.loads(path.read_text(encoding="utf-8"))
        unknown_top = set(data.keys()) - ALLOWED_TOP_KEYS
        assert not unknown_top, f"{path.name}: unknown top-level keys {unknown_top}"
        for section, entries in data.items():
            assert isinstance(entries, list) and entries, f"{path.name}: [{section}] must be non-empty list"
            for idx, entry in enumerate(entries):
                ctx = f"{path.name} [{section}#{idx}]"
                assert isinstance(entry, dict), f"{ctx} must be a table"
                unknown_fields = set(entry.keys()) - ALLOWED_FIELDS[section]
                assert not unknown_fields, f"{ctx}: unknown fields {unknown_fields}"
                for req in REQUIRED_NON_EMPTY_STR[section]:
                    val = entry.get(req)
                    assert isinstance(val, str) and val, f"{ctx}: missing/empty '{req}'"
                assert entry["schema"] in declared_schemas, f"{ctx}: unknown schema '{entry['schema']}'"

                if section == "candidate":
                    window = entry.get("window", 30)
                    assert isinstance(window, int) and not isinstance(window, bool) and window >= 1
                    if "max_rank" in entry:
                        mr = entry["max_rank"]
                        assert isinstance(mr, int) and not isinstance(mr, bool) and mr >= 0
                        assert window >= mr + 1, f"{ctx}: window must be >= max_rank + 1"
                    if "verify_commit" in entry:
                        assert isinstance(entry["verify_commit"], bool)
                elif section == "regression":
                    bs = entry.get("trailing_backspaces", 0)
                    assert isinstance(bs, int) and not isinstance(bs, bool) and bs >= 0
                    leads = entry.get("allowed_leading_syllables")
                    assert isinstance(leads, list) and leads and all(isinstance(x, str) and x for x in leads)
                    assert entry.get("window", 150) >= 1
                elif section == "order":
                    assert entry.get("window", 60) >= 2
                elif section == "top_co_present":
                    texts = entry.get("expected_texts")
                    assert isinstance(texts, list) and texts and all(isinstance(x, str) and x for x in texts)
                    mr = entry.get("max_rank", 1)
                    assert isinstance(mr, int) and not isinstance(mr, bool) and mr >= 0
                    assert entry.get("window", max(10, mr + 1)) >= mr + 1
                elif section == "user_dict_delete":
                    steps = entry.get("select_steps")
                    assert isinstance(steps, list) and steps and all(isinstance(x, str) and x for x in steps)
                    assert entry.get("window", 150) >= 1

                counts[section] += 1

    assert counts["candidate"] >= 45
    assert counts["regression"] >= 5
    assert counts["order"] >= 5
    assert counts["top_co_present"] >= 1
    assert counts["user_dict_delete"] >= 1
    assert sum(counts.values()) >= 57


def test_verify_script_has_no_embedded_cpp() -> None:
    source = VERIFIER_SCRIPT.read_text(encoding="utf-8")
    assert "CPP_VERIFIER" not in source
    assert "#include <rime_api.h>" not in source
    assert "rime_get_api()" not in source


def test_build_verifier_cmd_and_missing_tool_fails_loudly(tmp_path: Path) -> None:
    mod = _load_verifier_module()
    cmd = mod.build_verifier_cmd(
        tmp_path / "yaime_rime_verifier",
        tmp_path / "shared",
        tmp_path / "user",
        [tmp_path / "cases"],
        full_check=False,
        schema_filter="yaime_luanxu17",
        text_filter="ztgm",
    )
    assert cmd == [
        str(tmp_path / "yaime_rime_verifier"),
        "--shared-dir",
        str(tmp_path / "shared"),
        "--user-dir",
        str(tmp_path / "user"),
        "--cases",
        str(tmp_path / "cases"),
        "--no-full-check",
        "--schema",
        "yaime_luanxu17",
        "--filter",
        "ztgm",
    ]

    with mock.patch("shutil.which", return_value=None):
        code = mod.main(["--build-dir", str(tmp_path / "build")])
        assert code == 2
