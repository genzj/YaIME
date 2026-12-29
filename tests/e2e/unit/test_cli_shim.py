"""Host-only unit tests for yaime-e2e CLI argument translation and 39-scenario catalog integrity."""
from __future__ import annotations

import ast
from pathlib import Path

from yaime_e2e.cli import (
    SCENARIO_CATALOG,
    SCENARIO_MAP,
    SUITES_DIR,
    build_parser,
    build_pytest_args,
    format_scenario_list,
)


def test_scenario_catalog_has_all_39_unique_scenarios() -> None:
    names = [s.name for s in SCENARIO_CATALOG]
    assert len(names) == 39
    assert len(set(names)) == 39
    assert set(SCENARIO_MAP.keys()) == set(names)


def test_cli_build_pytest_args_all_and_tags() -> None:
    parser = build_parser()
    args = parser.parse_args(["--serial", "emulator-5556", "--tag", "english", "--skip-install", "--fail-fast"])
    code, pytest_args, err = build_pytest_args(args)
    assert code == 0 and err is None
    assert "--serial=emulator-5556" in pytest_args
    assert "--skip-install" in pytest_args
    assert "-x" in pytest_args
    assert "-m" in pytest_args and "english" in pytest_args
    assert str(SUITES_DIR) in pytest_args


def test_cli_build_pytest_args_specific_and_unknown_scenarios() -> None:
    parser = build_parser()
    args = parser.parse_args(["--scenario", "luanxu17_uniform, clipboard"])
    code, pytest_args, err = build_pytest_args(args)
    assert code == 0 and err is None
    assert any(a.endswith("test_luanxu17_core.py::test_luanxu17_uniform") for a in pytest_args)
    assert any(a.endswith("test_clipboard.py::test_clipboard") for a in pytest_args)

    bad = parser.parse_args(["--scenario", "nonexistent_scenario"])
    code2, _, err2 = build_pytest_args(bad)
    assert code2 == 2
    assert err2 is not None and "Unknown scenario" in err2


def test_format_scenario_list_mentions_every_scenario() -> None:
    listing = format_scenario_list()
    assert "39 total" in listing
    for spec in SCENARIO_CATALOG:
        assert spec.name in listing


def test_every_catalog_scenario_exists_in_its_suite_file() -> None:
    """Static AST check verifying all 39 catalog entries correspond to real test_<name> functions."""
    funcs_by_file: dict[str, set[str]] = {}
    for spec in SCENARIO_CATALOG:
        suite_path: Path = SUITES_DIR / spec.suite_file
        assert suite_path.exists(), f"Missing suite file: {suite_path}"
        if spec.suite_file not in funcs_by_file:
            tree = ast.parse(suite_path.read_text(encoding="utf-8"))
            funcs_by_file[spec.suite_file] = {
                node.name for node in ast.walk(tree) if isinstance(node, ast.FunctionDef)
            }
        expected_fn = f"test_{spec.name}"
        assert expected_fn in funcs_by_file[spec.suite_file], (
            f"Missing {expected_fn} in {spec.suite_file}"
        )
