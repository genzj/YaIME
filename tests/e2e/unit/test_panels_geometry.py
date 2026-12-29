"""Host-only unit tests for CandidateBar, ExpandedCandidates, EmojiPanel, and ClipboardPanel geometry."""
from __future__ import annotations

from yaime_e2e.driver.models import HarnessState
from yaime_e2e.helpers.panels import CandidateBar, ClipboardPanel, EmojiPanel, ExpandedCandidates


class _FakeDriver:
    def __init__(self, state: HarnessState):
        self.state = state
        self.taps: list[tuple[int, int]] = []

    def candidate_bar_bounds(self, state: HarnessState):
        ime_top = state.screen_h - state.ime_inset_px
        return (0, ime_top, state.screen_w, ime_top + int(58 * state.density))

    def keyboard_deck_bounds(self, state: HarnessState):
        ime_top = state.screen_h - state.ime_inset_px
        top = ime_top + int(58 * state.density)
        return (0, top, state.screen_w, top + int(state.height_portrait_dp * state.density))

    def tap(self, x: int, y: int, pause_s: float = 0.14) -> None:
        self.taps.append((x, y))


def _sample_state() -> HarnessState:
    return HarnessState.from_json(
        {
            "screenW": 1080,
            "screenH": 2400,
            "density": 2.625,
            "imeInsetPx": 920,
            "navBarInsetPx": 63,
            "heightPortraitDp": 268,
            "imeVisible": True,
        }
    )


def test_candidate_bar_coordinates_lie_inside_bar_bounds() -> None:
    s = _sample_state()
    d = _FakeDriver(s)
    bar = CandidateBar(d, s)  # type: ignore[arg-type]

    assert bar.left == 0 and bar.right == 1080
    assert bar.top == 1480
    assert bar.top < bar.pill_y < bar.candidate_y < bar.bottom
    ex, ey = bar.expand_pos
    assert bar.right - 100 < ex < bar.right
    assert bar.top < ey < bar.bottom

    bar.tap_expand()
    assert d.taps[-1] == (ex, ey)


def test_expanded_candidates_columns_are_monotonically_spaced() -> None:
    s = _sample_state()
    d = _FakeDriver(s)
    grid = ExpandedCandidates(d, s)  # type: ignore[arg-type]
    xs = [grid.cell_pos(row=0, col=c)[0] for c in range(4)]
    assert xs == sorted(xs)
    assert grid.cell_pos(row=1, col=0)[1] > grid.cell_pos(row=0, col=0)[1]


def test_emoji_and_clipboard_panels_geometry_inside_deck() -> None:
    s = _sample_state()
    d = _FakeDriver(s)
    emoji = EmojiPanel(d, s)  # type: ignore[arg-type]
    clip = ClipboardPanel(d, s)  # type: ignore[arg-type]

    f0x, f0y = emoji.frequent_slot_pos(0)
    f9x, f9y = emoji.frequent_slot_pos(9)
    assert f0y == f9y
    assert emoji.dl < f0x < f9x < emoji.dr

    ax, ay = clip.active_tab_pos
    px, py = clip.pinned_tab_pos
    assert ay == py
    assert clip.dl < ax < px < clip.clear_all_pos[0] < clip.dr
