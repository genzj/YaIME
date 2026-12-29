"""Page Objects centralizing screen-dp coordinates for YaIME bars and auxiliary panels."""
from __future__ import annotations

from typing import Callable, Optional, Tuple

from yaime_e2e.driver.client import AvdImeDriver
from yaime_e2e.driver.models import HarnessState


class CandidateBar:
    """Coordinate and interaction helper for CandidateBarView (top 58dp strip of IME)."""

    def __init__(self, driver: AvdImeDriver, state: HarnessState):
        self.driver = driver
        self.state = state
        self.left, self.top, self.right, self.bottom = driver.candidate_bar_bounds(state)
        self.density = state.density

    @property
    def center_y(self) -> int:
        return (self.top + self.bottom) // 2

    @property
    def pill_y(self) -> int:
        return self.top + int(12 * self.density)

    @property
    def candidate_y(self) -> int:
        return self.top + int(41 * self.density)

    @property
    def expand_pos(self) -> Tuple[int, int]:
        return self.right - int(22 * self.density), self.bottom - int(17 * self.density)

    @property
    def clear_pos(self) -> Tuple[int, int]:
        return self.right - int(18 * self.density), self.top + int(12 * self.density)

    @property
    def dismiss_pos(self) -> Tuple[int, int]:
        return self.right - int(24 * self.density), self.center_y

    @property
    def quick_paste_chip_pos(self) -> Tuple[int, int]:
        return self.state.screen_w // 2 - int(36 * self.density), self.center_y

    @property
    def quick_paste_close_pos(self) -> Tuple[int, int]:
        return self.state.screen_w - int(22 * self.density), self.center_y

    def candidate_pos_dp(self, x_dp: float) -> Tuple[int, int]:
        return self.left + int(x_dp * self.density), self.candidate_y

    def pill_pos_dp(self, x_dp: float) -> Tuple[int, int]:
        return self.left + int(x_dp * self.density), self.pill_y

    def tap_expand(self, pause_s: float = 0.35) -> None:
        self.driver.tap(*self.expand_pos, pause_s=pause_s)

    def tap_clear(self, pause_s: float = 0.2) -> None:
        self.driver.tap(*self.clear_pos, pause_s=pause_s)

    def tap_dismiss(self, pause_s: float = 0.35) -> None:
        self.driver.tap(*self.dismiss_pos, pause_s=pause_s)

    def tap_candidate_dp(self, x_dp: float, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.candidate_pos_dp(x_dp), pause_s=pause_s)

    def tap_pill_dp(self, x_dp: float, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.pill_pos_dp(x_dp), pause_s=pause_s)

    def tap_quick_paste(self, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.quick_paste_chip_pos, pause_s=pause_s)

    def dismiss_quick_paste(self, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.quick_paste_close_pos, pause_s=pause_s)

    def drag_candidate_up(
        self,
        x_dp: float = 32.0,
        target_y_offset_from_top_dp: float = -32.0,
        steps: int = 6,
        hold_before_move_ms: int = 60,
        on_before_up: Optional[Callable[[], None]] = None,
        pause_after_up_s: float = 0.25,
    ) -> None:
        cx, cy = self.candidate_pos_dp(x_dp)
        ty = self.top + int(target_y_offset_from_top_dp * self.density)
        self.driver.drag(
            cx,
            cy,
            cx,
            ty,
            steps=steps,
            hold_before_move_ms=hold_before_move_ms,
            on_before_up=on_before_up,
            pause_after_up_s=pause_after_up_s,
        )


class ExpandedCandidates:
    """Coordinate and interaction helper for the 4-column ExpandedCandidateView grid."""

    def __init__(self, driver: AvdImeDriver, state: HarnessState, cols: int = 4):
        self.driver = driver
        self.state = state
        self.cols = cols
        self.dl, self.dt, self.dr, self.db = driver.keyboard_deck_bounds(state)
        self.density = state.density

    def cell_pos(self, row: int, col: int, row_height_dp: float = 48.0) -> Tuple[int, int]:
        frac_x = (col + 0.5) / float(self.cols)
        x = self.dl + int((self.dr - self.dl) * frac_x)
        y = self.dt + int((row * row_height_dp + row_height_dp * 0.5) * self.density)
        return x, y

    def tap_cell(self, row: int, col: int, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.cell_pos(row, col), pause_s=pause_s)

    def drag_cell_to_delete(
        self,
        row: int,
        col: int,
        hold_before_move_ms: int = 360,
        on_after_hold: Optional[Callable[[], None]] = None,
        on_before_up: Optional[Callable[[], None]] = None,
        pause_after_up_s: float = 0.25,
    ) -> None:
        cx, cy = self.cell_pos(row, col)
        _, ct, _, _ = self.driver.candidate_bar_bounds(self.state)
        self.driver.drag(
            cx,
            cy,
            cx,
            ct - int(32 * self.density),
            steps=6,
            hold_before_move_ms=hold_before_move_ms,
            on_after_hold=on_after_hold,
            on_before_up=on_before_up,
            pause_after_up_s=pause_after_up_s,
        )


class PanelBottomBar:
    """Shared bottom action bar geometry for SymbolPanelView, Emoji tab, and ClipboardPanelView."""

    def __init__(self, driver: AvdImeDriver, state: HarnessState):
        self.driver = driver
        self.state = state
        self.dl, self.dt, self.dr, self.db = driver.keyboard_deck_bounds(state)
        self.density = state.density

    @property
    def bottom_y(self) -> int:
        return self.db - int(22 * self.density)

    @property
    def return_pos(self) -> Tuple[int, int]:
        return int(self.dl + (self.dr - self.dl) * 0.18), self.bottom_y

    @property
    def lock_pos(self) -> Tuple[int, int]:
        return int(self.state.screen_w * 0.53), self.bottom_y

    @property
    def backspace_pos(self) -> Tuple[int, int]:
        return int(self.state.screen_w * 0.84), self.bottom_y

    def tap_return(self, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.return_pos, pause_s=pause_s)

    def tap_lock(self, pause_s: float = 0.2) -> None:
        self.driver.tap(*self.lock_pos, pause_s=pause_s)

    def tap_backspace(self, pause_s: float = 0.2) -> None:
        self.driver.tap(*self.backspace_pos, pause_s=pause_s)

    def hold_backspace(self, hold_ms: int = 850, pause_after_up_s: float = 0.25) -> None:
        x, y = self.backspace_pos
        self.driver.long_press_point(x, y, hold_ms=hold_ms, pause_after_up_s=pause_after_up_s)


class EmojiPanel(PanelBottomBar):
    """Coordinate and interaction helper for SymbolPanelView's Emoji tab and inline search bar."""

    @property
    def category_bar_y(self) -> int:
        return int(self.db - 62 * self.density)

    @property
    def search_btn_pos(self) -> Tuple[int, int]:
        return int(self.dl + 38 * self.density), self.category_bar_y

    def frequent_slot_pos(self, slot: int) -> Tuple[int, int]:
        pad = 8 * self.density
        cell_w = ((self.dr - self.dl) - 2 * pad) / 10.0
        return int(self.dl + pad + (slot + 0.5) * cell_w), int(self.dt + 71 * self.density)

    def grid_cell_pos(self, col: int) -> Tuple[int, int]:
        pad = 4 * self.density
        cell_w = ((self.dr - self.dl) - 2 * pad) / 7.0
        return int(self.dl + pad + (col + 0.5) * cell_w), int(self.dt + 123 * self.density)

    def category_pos(self, x_dp: float) -> Tuple[int, int]:
        return int(self.dl + x_dp * self.density), self.category_bar_y

    def search_result_pos(self, search_state: HarnessState, x_dp: float = 28.0) -> Tuple[int, int]:
        search_ime_top = search_state.screen_h - search_state.ime_inset_px
        return int(x_dp * self.density), int(search_ime_top + 64 * self.density)

    def search_back_pos(self, search_state: HarnessState) -> Tuple[int, int]:
        search_ime_top = search_state.screen_h - search_state.ime_inset_px
        return int(20 * self.density), int(search_ime_top + 20 * self.density)

    def tap_frequent(self, slot: int, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.frequent_slot_pos(slot), pause_s=pause_s)

    def tap_grid(self, col: int, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.grid_cell_pos(col), pause_s=pause_s)

    def tap_category(self, x_dp: float, pause_s: float = 0.25) -> None:
        self.driver.tap(*self.category_pos(x_dp), pause_s=pause_s)

    def open_search(self, pause_s: float = 0.35) -> HarnessState:
        self.driver.tap(*self.search_btn_pos, pause_s=pause_s)
        return self.driver.query_state()

    def tap_search_result(self, search_state: HarnessState, x_dp: float = 28.0, pause_s: float = 0.3) -> None:
        self.driver.tap(*self.search_result_pos(search_state, x_dp=x_dp), pause_s=pause_s)

    def tap_back_from_search(self, search_state: HarnessState, pause_s: float = 0.35) -> None:
        self.driver.tap(*self.search_back_pos(search_state), pause_s=pause_s)


class ClipboardPanel(PanelBottomBar):
    """Coordinate and interaction helper for ClipboardPanelView (2-column grid + popups)."""

    @property
    def tab_y(self) -> int:
        return self.dt + int(19 * self.density)

    @property
    def active_tab_pos(self) -> Tuple[int, int]:
        return self.dl + int(48 * self.density), self.tab_y

    @property
    def pinned_tab_pos(self) -> Tuple[int, int]:
        return self.dl + int(134 * self.density), self.tab_y

    @property
    def clear_all_pos(self) -> Tuple[int, int]:
        return self.dr - int(28 * self.density), self.tab_y

    @property
    def card0_pos(self) -> Tuple[int, int]:
        return self.dl + (self.dr - self.dl) // 4, self.dt + int(72 * self.density)

    @property
    def popup_y(self) -> int:
        return self.dt + int(128 * self.density)

    @property
    def clear_confirm_y(self) -> int:
        return self.dt + int(88 * self.density)

    def tap_active_tab(self, pause_s: float = 0.3) -> None:
        self.driver.tap(*self.active_tab_pos, pause_s=pause_s)

    def tap_pinned_tab(self, pause_s: float = 0.3) -> None:
        self.driver.tap(*self.pinned_tab_pos, pause_s=pause_s)

    def tap_card0(self, pause_s: float = 0.3) -> None:
        self.driver.tap(*self.card0_pos, pause_s=pause_s)

    def long_press_card0(self) -> None:
        self.driver.long_press_point(*self.card0_pos)

    def tap_popup_offset(self, dx_dp: float, pause_s: float = 0.3) -> None:
        x0, _ = self.card0_pos
        self.driver.tap(x0 + int(dx_dp * self.density), self.popup_y, pause_s=pause_s)

    def tap_clear_all(self, pause_s: float = 0.3) -> None:
        self.driver.tap(*self.clear_all_pos, pause_s=pause_s)

    def tap_clear_cancel(self, pause_s: float = 0.3) -> None:
        self.driver.tap(self.dr - int(118 * self.density), self.clear_confirm_y, pause_s=pause_s)

    def tap_clear_confirm(self, pause_s: float = 0.35) -> None:
        self.driver.tap(self.dr - int(46 * self.density), self.clear_confirm_y, pause_s=pause_s)
