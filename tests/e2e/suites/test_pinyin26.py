"""AVD E2E PoC smoke verification for Issue #23 (26-Key Chinese Full Pinyin & Quick Setup Wizard)."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.driver.models import SETUP_WIZARD_COMPONENT
from yaime_e2e.helpers.panels import CandidateBar
from yaime_e2e.helpers.session import ImeSession
from yaime_e2e.helpers.settings import SettingsNavigator
from yaime_e2e.helpers.wait import wait_for_text


@pytest.mark.chinese
@pytest.mark.rime
@pytest.mark.visual
def test_pinyin26_poc_smoke(ime_session: ImeSession) -> None:
    """PoC smoke check: 26-key full pinyin, dynamic ⇧/分词, persistent English CAPS mode, Luanxu-aligned pairs, and Setup Wizard."""
    d, s = ime_session.start(mode="text", chinese_mode="FULL_PINYIN_26")
    assert s is not None
    assert s.chinese_mode == "FULL_PINYIN_26"
    d.checkpoint("pinyin26_01_idle_light")

    # 1. Core 26-key full pinyin typing: nihao + Space -> 你好
    d.tap_keys("pinyin26", list("nihao"), state=s, pause_s=0.25)
    d.checkpoint("pinyin26_02_composing_nihao_sep_key")
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = wait_for_text(d, "你好")

    # 2. Dynamic 分词 (') key during Chinese composing: xi + 分词 + an + Space -> 西安
    d.tap_keys("pinyin26", ["x", "i"], state=s, pause_s=0.2)
    d.tap_key("pinyin26", "sep", state=s, pause_s=0.18)
    d.tap_keys("pinyin26", ["a", "n"], state=s, pause_s=0.25)
    d.checkpoint("pinyin26_03_composing_xian_with_sep")
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = wait_for_text(d, "你好西安")

    # 3. Super-jianpin & v -> ü: wsm -> 为什么, nvren -> 女人
    d.tap_keys("pinyin26", list("wsm"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = wait_for_text(d, "你好西安为什么")

    d.tap_keys("pinyin26", list("nvren"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = wait_for_text(d, "你好西安为什么女人")

    # 4. Persistent Caps Lock English uppercase dictionary mode (⇪ stays active across commits!)
    d.long_press_key("pinyin26", "shift", hold_ms=460, state=s)
    d.checkpoint("pinyin26_04_capslock_english_mode")
    d.tap_keys("pinyin26", list("hel"), state=s, pause_s=0.25)
    d.checkpoint("pinyin26_05_capslock_english_candidates")
    # Tap second candidate ("HELLO" from melt_eng dictionary) -> commits uppercase and keeps CAPS_LOCK ON
    bar = CandidateBar(d, s)
    bar.tap_candidate_dp(92.0, pause_s=0.25)
    s = d.query_state()
    assert s.text.startswith("你好西安为什么女人HE") and s.text == "你好西安为什么女人" + s.text[len("你好西安为什么女人") :].upper(), (
        f"Expected ALL-UPPERCASE English dict candidate commit, got {s.text!r}"
    )
    prefix_after_word1 = s.text

    # Without re-pressing Caps Lock, type second word 'ai' + Space -> still ALL-UPPERCASE!
    d.tap_keys("pinyin26", ["a", "i"], state=s, pause_s=0.22)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = wait_for_text(d, prefix_after_word1 + "AI")

    # Tap ⇪ to exit English CAPS mode -> returns to Chinese 26-key full pinyin
    d.tap_key("pinyin26", "shift", state=s, pause_s=0.22)
    d.tap_keys("pinyin26", list("nihao"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = wait_for_text(d, prefix_after_word1 + "AI你好")

    # 5. Luanxu-aligned CommitPair flick-up on 'g' -> （） with cursor placed inside
    d.flick_key("pinyin26", "g", "up", state=s)
    s = wait_for_text(d, prefix_after_word1 + "AI你好（）")
    assert s.sel_start == len(s.text) - 1, f"CommitPair should place cursor inside （）, got sel={s.sel_start}/{len(s.text)}"

    # 6. Quick Setup Wizard (4-step guided flow) launched from Settings hub renders Layout & Live Theme Preview cleanly
    d.open_settings_from_launcher()
    time.sleep(0.6)
    nav = SettingsNavigator(d)
    assert nav.tap_text("快速设置向导", pause_s=0.6), "Could not open SetupWizardActivity from Settings hub"
    nav.assert_top_activity("SetupWizardActivity")
    xml1 = nav.dump_xml()
    assert nav.has_text("选择中文键盘布局", xml=xml1)
    assert nav.has_text("26键全拼（推荐 / 默认）", xml=xml1)
    d.checkpoint("pinyin26_06_setup_wizard_step1_layout")

    assert nav.tap_text("下一步", pause_s=0.5)
    xml2 = nav.dump_xml()
    assert nav.has_text("选择键盘外观主题", xml=xml2)
    d.checkpoint("pinyin26_07_setup_wizard_step2_theme")
    d.press_back(pause_s=0.4)
