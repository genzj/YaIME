#!/usr/bin/env python3
"""
Backwards-compatible CLI shim for YaIME's modular AVD E2E & visual-loopback test suite.

Usage (managed by uv):
  uv run yaime-e2e --scenario all
  uv run yaime-e2e --list
  uv run yaime-e2e --tag english --skip-install
  uv run python tests/e2e/run_e2e.py --scenario luanxu17_uniform --skip-install
"""
from __future__ import annotations

import sys

try:
    from yaime_e2e.cli import main
except ModuleNotFoundError as exc:
    print(
        f"ERROR: Could not import '{exc.name}'. YaIME E2E tests are managed with uv + pytest.\n"
        "Run once from repo root:\n"
        "  uv sync\n"
        "Then execute via:\n"
        "  uv run yaime-e2e --scenario all\n"
        "  # or: uv run python tests/e2e/run_e2e.py --scenario all",
        file=sys.stderr,
    )
    sys.exit(2)


if __name__ == "__main__":
    sys.exit(main())
