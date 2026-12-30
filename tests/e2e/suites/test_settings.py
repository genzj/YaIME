"""Settings hub, sub-pages, single-Back task hygiene, haptics, editors, and height resize E2E tests."""
from __future__ import annotations

import re
import time

import pytest

from yaime_e2e.helpers import ImeSession, SettingsNavigator


@pytest.mark.settings
@pytest.mark.visual
def test_height_resize(ime_session: ImeSession) -> None:
    """Inline keyboard height resize bar drag/reset/done and HeightPreviewActivity 4-mode switcher."""
    d, s0 = ime_session.start(mode="text", height_portrait_dp=268)
    assert s0 is not None
    orig_inset = s0.ime_inset_px

    # Long-press 中/En key -> select "↕ 高度调节"
    d.long_press_slide_key("pinyin26", "lang", slide_dx_dp=20.0, hold_ms=420, state=s0)
    time.sleep(0.25)

    s_open = d.query_state()
    assert s_open.ime_inset_px > orig_inset + int(20 * s0.density)

    # Drag resize bar grip UP by 60dp
    grip_x = s_open.screen_w // 2
    grip_y = s_open.screen_h - s_open.ime_inset_px + int(16 * s_open.density)
    d.drag(grip_x, grip_y, grip_x, grip_y - int(60 * s_open.density))
    s_tall = d.query_state()
    d.checkpoint("inline_height_resized")
    assert s_tall.height_portrait_dp > 268

    # Tap 重置 -> restores 268dp
    bar_row_y = s_tall.screen_h - s_tall.ime_inset_px + int(32 * s_tall.density)
    d.tap(s_tall.screen_w - int(96 * s_tall.density), bar_row_y, pause_s=0.35)
    s_reset = d.query_state()
    assert s_reset.height_portrait_dp == 268

    # Tap 完成 -> closes resize bar cleanly
    reset_bar_row_y = s_reset.screen_h - s_reset.ime_inset_px + int(32 * s_reset.density)
    d.tap(s_reset.screen_w - int(36 * s_reset.density), reset_bar_row_y, pause_s=0.35)
    assert abs(d.query_state().ime_inset_px - orig_inset) <= 8

    # Open HeightPreviewActivity & exercise 4-mode switcher
    d.open_height_preview()
    d.checkpoint("height_preview_activity")

    assert d.tap_ui_text("URL", pause_s=0.6)
    assert d.ime_input_shown()
    d.checkpoint("height_preview_url_ime")

    assert d.tap_ui_text("邮箱", pause_s=0.6)
    d.checkpoint("height_preview_email_ime")

    assert d.tap_ui_text("数字", pause_s=0.6)
    d.checkpoint("height_preview_number_ime")

    assert d.tap_ui_text("收起键盘", pause_s=0.6)
    d.checkpoint("height_preview_collapsed_back")


@pytest.mark.settings
def test_settings_and_editors(ime_session: ImeSession) -> None:
    """Settings activity, App Info icon, numeric/password/FORCE_ASCII editors, and isAsciiCapable subtype."""
    d, _ = ime_session.start(open_harness=False)
    d.open_settings()
    d.checkpoint("settings_activity")

    d.shell("am", "start", "-a", "android.settings.APPLICATION_DETAILS_SETTINGS", "-d", "package:info.genzj.yaime")
    time.sleep(1.2)
    d.checkpoint("yaime_app_info_icon")

    # Numeric editor -> 9-key numpad
    s_num = d.open_harness(mode="number", clear=True)
    d.tap_keys("numpad9", ["4", "2"], state=s_num)
    assert d.query_state().text == "42"

    # Password editor -> direct-commit English 26-key
    s_pwd = d.open_harness(mode="password", clear=True)
    d.checkpoint("password_direct_en")
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_pwd)
    assert d.query_state().text == "ab"

    # Subtype declares isAsciiCapable=true and stays active under IME_FLAG_FORCE_ASCII
    ime_dump = d.shell("dumpsys", "input_method", check=False)
    yaime_block_match = re.search(
        r"mId=info\.genzj\.yaime/\.ime\.YaImeService\b.*?(?=\n\s*InputMethod #\d+:|\Z)",
        ime_dump,
        re.DOTALL,
    )
    assert yaime_block_match is not None, "dumpsys input_method should list YaIME service"
    yaime_block = yaime_block_match.group(0)
    assert "mSubtypeLocale=zh_CN" in yaime_block and "mIsAsciiCapable=true" in yaime_block, (
        f"YaIME zh_CN subtype should declare mIsAsciiCapable=true; got:\n{yaime_block[-400:]}"
    )

    s_ascii = d.open_harness(mode="password_force_ascii", clear=True)
    d.checkpoint("password_force_ascii_yaime")
    post_ascii_dump = d.shell("dumpsys", "input_method", check=False)
    assert "mCurMethodId=info.genzj.yaime/.ime.YaImeService" in post_ascii_dump
    d.tap_keys("en_qwerty26", ["x", "y"], state=s_ascii)
    assert d.query_state().text == "xy"


@pytest.mark.settings
def test_haptic_settings(ime_session: ImeSession) -> None:
    """HapticSettingsActivity, haptic themes, classic duration selector, live try-out pad, and persistence."""
    d, s = ime_session.start(mode="text")
    assert s is not None
    assert s.haptic_theme == "CRISP"
    assert s.haptic_strength == "MEDIUM"

    # 1. Light mode (CRISP) + live try-out pad
    d.open_haptic_settings()
    d.checkpoint("haptic_studio_crisp_light")
    d.tap(int(s.screen_w * 0.16), int(s.screen_h * 0.855), pause_s=0.35)
    d.checkpoint("haptic_studio_tryout_tap")
    d.tap(int(s.screen_w * 0.84), int(s.screen_h * 0.795), pause_s=0.75)

    # 2. CLASSIC + STRONG + LONG
    d.open_harness(mode="text", clear=True)
    s_classic = ime_session.set_pref(
        haptic_theme="CLASSIC",
        haptic_strength="STRONG",
        haptic_classic_duration="LONG",
    )
    assert s_classic.haptic_theme == "CLASSIC"
    assert s_classic.haptic_strength == "STRONG"
    assert s_classic.haptic_classic_duration == "LONG"

    d.open_haptic_settings()
    d.drag(s.screen_w // 2, int(s.screen_h * 0.65), s.screen_w // 2, int(s.screen_h * 0.30), steps=6, pause_after_up_s=0.35)
    d.checkpoint("haptic_studio_classic_light")

    # 3. Dark mode MECHANICAL + WOOD theme live IME typing
    ime_session.set_night_mode(True)
    d.open_harness(mode="text", clear=True)
    s_mech = ime_session.set_pref(haptic_theme="MECHANICAL", haptic_strength="STRONG")
    assert s_mech.haptic_theme == "MECHANICAL"
    d.open_haptic_settings()
    d.checkpoint("haptic_studio_mechanical_dark")

    d.open_settings()
    d.checkpoint("haptic_card_in_settings_dark")

    ime_session.set_night_mode(False)
    s_wood = d.open_harness(mode="text", clear=True)
    s_wood = ime_session.set_pref(haptic_theme="WOOD", haptic_strength="LIGHT")
    assert s_wood.haptic_theme == "WOOD"
    assert s_wood.haptic_strength == "LIGHT"
    d.tap_keys("pinyin26", ["n", "i", "space"], state=s_wood)
    assert len(d.query_state().text.strip()) >= 1


@pytest.mark.settings
def test_settings_single_back(ime_session: ImeSession) -> None:
    """Issue #13: Settings opened from IME returns directly to host app on a single Back press."""
    d, _ = ime_session.start(open_harness=False)

    # 1. Pre-existing launcher SettingsActivity (fresh task) -> Harness -> IME flick -> single Back returns to Harness
    d.open_settings_from_launcher(clear_task=True)
    nav = SettingsNavigator(d)
    nav.assert_top_activity("SettingsActivity")
    d.press_home()

    s = d.open_harness(mode="text", clear=True)
    nav = SettingsNavigator(d, s.screen_w, s.screen_h)
    assert s.ime_visible
    d.flick_lang_to_settings("pinyin26", state=s)
    nav.assert_top_activity("SettingsActivity")
    assert d.task_activity_count("info.genzj.yaime ") == 1
    d.checkpoint("issue13_settings_from_ime_existing_task")

    d.press_back(pause_s=0.9)
    nav.assert_top_activity("ImeTestHarnessActivity")
    s_back = d.query_state()
    assert s_back.ime_visible
    d.tap_keys("pinyin26", ["n", "i", "space"], state=s_back)
    assert len(d.query_state().text.strip()) >= 1
    d.checkpoint("issue13_returned_single_back_typed")

    # 2. Pre-existing SettingsActivity + stale ThemeSettingsActivity -> Host -> IME flick -> single Back
    d.open_settings_from_launcher()
    nav.require_tap_scrolling("外观主题")
    nav.assert_top_activity("ThemeSettingsActivity")
    d.press_home()

    s2 = d.open_harness(mode="text", clear=True)
    d.flick_lang_to_settings("pinyin26", state=s2)
    nav.assert_top_activity("SettingsActivity")
    assert d.task_activity_count("info.genzj.yaime ") == 1
    d.press_back(pause_s=0.9)
    nav.assert_top_activity("ImeTestHarnessActivity")

    # 3. External third-party host app (Android Settings Search) -> IME flick -> single Back
    d.open_settings_from_launcher()
    d.press_home()
    d.shell("am", "start", "--activity-clear-task", "-a", "android.settings.APP_SEARCH_SETTINGS")
    time.sleep(1.5)
    nav.assert_top_activity("SearchActivity")
    assert d.ime_input_shown()
    d.flick_lang_to_settings("pinyin26", state=None)
    nav.assert_top_activity("SettingsActivity")
    assert d.task_activity_count("info.genzj.yaime ") == 1
    d.press_back(pause_s=0.9)
    nav.assert_top_activity("SearchActivity")
    assert d.ime_input_shown()
    d.checkpoint("issue13_external_host_single_back")

    # 4. Normal desktop launcher entry + sub-settings back stack integrity
    d.press_home()
    d.open_settings_from_launcher()
    nav.assert_top_activity("SettingsActivity")

    nav.require_tap_scrolling("外观主题")
    nav.assert_top_activity("ThemeSettingsActivity")
    d.press_back(pause_s=0.75)
    nav.assert_top_activity("SettingsActivity")

    nav.require_tap_scrolling("键盘高度与输入测试")
    nav.assert_top_activity("HeightPreviewActivity")
    if d.ime_input_shown():
        d.press_back(pause_s=0.5)
    d.press_back(pause_s=0.75)
    nav.assert_top_activity("SettingsActivity")

    nav.require_tap_scrolling("关于与开源许可")
    nav.assert_top_activity("AboutActivity")
    nav.require_tap_scrolling("开源许可与致谢")
    nav.assert_top_activity("LicensesActivity")
    d.press_back(pause_s=0.75)
    nav.assert_top_activity("AboutActivity")
    d.press_back(pause_s=0.75)
    nav.assert_top_activity("SettingsActivity")


@pytest.mark.settings
@pytest.mark.visual
def test_settings_multilevel(ime_session: ImeSession) -> None:
    """Issue #30: Multi-level Settings hub, hidden setup card, sub-pages, live summaries, and system IME entry."""
    d, _ = ime_session.start(open_harness=False)
    nav = SettingsNavigator(d)

    # 1. Main hub in Light mode (setup card hidden when YaIME is active)
    d.open_settings_from_launcher()
    time.sleep(0.6)
    xml_hub = nav.dump_xml()
    assert not nav.has_text("启用输入法", xml=xml_hub), "Setup card must be hidden when YaIME is active"
    for expected in (
        "中文输入",
        "英文输入",
        "外观主题",
        "键盘高度与输入测试",
        "触感反馈",
        "通用与剪贴板",
        "系统输入法与键盘设置",
        "关于与开源许可",
    ):
        assert nav.has_text(expected, xml=xml_hub), f"Settings hub must contain entry {expected!r}"
    d.checkpoint("issue30_01_hub_light")

    # 2. ChineseSettingsActivity -> switch to Luanxu 17 + split grid -> live summary updates
    assert nav.tap_text("中文输入", pause_s=0.6)
    nav.assert_top_activity("ChineseSettingsActivity")
    d.checkpoint("issue30_02_chinese_light")
    assert nav.tap_text("百度乱序17拼音", pause_s=0.4)
    assert nav.tap_text("左右分离+中栏标点", pause_s=0.4)
    ime_session.set_pref(chinese_mode="LUANXU_17", grid_style="SPLIT_3X3")  # mark dirty for cleanup
    d.press_back(pause_s=0.5)
    assert nav.has_text("左右分离"), "Settings hub summary must reflect updated Chinese split grid"

    # 3. EnglishSettingsActivity -> T9 -> live summary updates
    assert nav.tap_text("英文输入", pause_s=0.6)
    nav.assert_top_activity("EnglishSettingsActivity")
    d.checkpoint("issue30_03_english_light")
    assert nav.tap_text("9键 T9 预测", pause_s=0.4)
    d.press_back(pause_s=0.5)
    assert nav.has_text("9键 T9 预测"), "Settings hub summary must reflect updated English T9 mode"

    # 4. GeneralSettingsActivity -> 30-day clipboard TTL -> live summary updates
    assert nav.tap_text("通用与剪贴板", pause_s=0.6)
    nav.assert_top_activity("GeneralSettingsActivity")
    d.checkpoint("issue30_04_general_light")
    assert nav.tap_text("30天", pause_s=0.4)
    d.press_back(pause_s=0.5)
    assert nav.has_text("剪贴板保留 30 天"), "Settings hub summary must reflect updated clipboard TTL"

    # 5. AboutActivity + LicensesActivity
    assert nav.tap_text("关于与开源许可", pause_s=0.7)
    nav.assert_top_activity("AboutActivity")
    time.sleep(0.4)
    d.checkpoint("issue30_05_about_light")
    assert nav.tap_text("开源许可与致谢", pause_s=0.6)
    nav.assert_top_activity("LicensesActivity")
    d.press_back(pause_s=0.5)
    nav.assert_top_activity("AboutActivity")
    d.press_back(pause_s=0.5)

    # 6. Dark mode hub
    ime_session.set_night_mode(True)
    time.sleep(0.5)
    d.open_settings_from_launcher()
    time.sleep(0.5)
    d.checkpoint("issue30_06_hub_dark")

    # 7. System IME settings button opens Android system keyboard settings
    assert nav.tap_text("系统输入法与键盘设置", pause_s=0.8)
    top_sys = d.top_resumed_activity()
    assert "settings" in top_sys.lower() and "yaime" not in top_sys.lower(), (
        f"System IME settings entry must open Android Settings, got {top_sys}"
    )
    d.checkpoint("issue30_07_system_ime_settings")
    d.press_back(pause_s=0.5)


@pytest.mark.settings
@pytest.mark.visual
def test_setup_wizard_and_chinese_settings(ime_session: ImeSession) -> None:
    """Issue #64: Full 4-step SetupWizardActivity, ChineseSettingsActivity live switching, and fresh-pref fallback."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    assert s.chinese_mode == "LUANXU_17"

    # 1. Fresh-preference fallback -> defaults to FULL_PINYIN_26 and setup_wizard_completed=False
    s_fresh = ime_session.set_pref(clear_all_prefs=True)
    assert s_fresh.chinese_mode == "FULL_PINYIN_26", (
        f"Fresh preferences must default to FULL_PINYIN_26, got {s_fresh.chinese_mode!r}"
    )
    assert not s_fresh.setup_wizard_completed, "Fresh preferences must default setup_wizard_completed=False"

    # 2. Launch Settings from launcher and open SetupWizardActivity via "快速设置向导"
    d.open_settings_from_launcher(clear_task=True)
    nav = SettingsNavigator(d, s.screen_w, s.screen_h)
    nav.assert_top_activity("SettingsActivity")
    assert nav.tap_text("快速设置向导", pause_s=0.6), "Could not open SetupWizardActivity from Settings hub"
    nav.assert_top_activity("SetupWizardActivity")

    # Step 1: Choose Layout (26-Key default vs Luanxu 17 grid toggle visibility)
    xml1 = nav.dump_xml()
    assert nav.has_text("选择中文键盘布局", xml=xml1)
    assert nav.has_text("26键全拼（推荐 / 默认）", xml=xml1)
    assert not nav.has_text("乱序17键位排布风格", xml=xml1), "Luanxu grid selector must stay hidden for 26-Key default"
    d.checkpoint("wizard_01_step1_layout_p26")

    assert nav.tap_text("百度乱序17拼音", pause_s=0.4)
    xml1_lx = nav.dump_xml()
    assert nav.has_text("乱序17键位排布风格", xml=xml1_lx), "Luanxu grid selector must appear when Luanxu 17 is chosen"
    assert nav.tap_text("26键全拼（推荐 / 默认）", pause_s=0.4)
    assert not nav.has_text("乱序17键位排布风格"), "Luanxu grid selector must hide when switching back to 26-Key"

    # Step 2: Theme & Appearance live KeyboardView preview
    assert nav.tap_text("下一步", pause_s=0.5)
    xml2 = nav.dump_xml()
    assert nav.has_text("选择键盘外观主题", xml=xml2)
    d.checkpoint("wizard_02_step2_theme_light")

    assert nav.tap_text("强制深色模式", pause_s=0.4)
    assert nav.tap_text("Catppuccin", pause_s=0.4)
    d.checkpoint("wizard_03_step2_theme_catppuccin_dark")
    assert nav.tap_text("跟随系统深浅色", pause_s=0.4)
    assert nav.tap_text("经典默认", pause_s=0.4) or nav.tap_text("默认", pause_s=0.4)

    # Step 3: Enable & Switch IME system status (Step 2 theme list scrolls, so scroll to bottom nav bar)
    nav.require_tap_scrolling("下一步", pause_s=0.5)
    xml3 = nav.dump_xml()
    assert nav.has_text("已在系统设置中启用 YaIME", xml=xml3)
    assert nav.has_text("已将 YaIME 设为当前输入法", xml=xml3)
    d.checkpoint("wizard_04_step3_enable_ime")

    # Step 4: Ready -> 完成 marks setup_wizard_completed=True
    assert nav.tap_text("下一步", pause_s=0.5)
    xml4 = nav.dump_xml()
    assert nav.has_text("完成", xml=xml4)
    assert nav.has_text("更多设置 ›", xml=xml4)
    d.checkpoint("wizard_05_step4_ready")

    assert nav.tap_text("完成", pause_s=0.6)
    s_done = d.open_harness(mode="text", clear=True)
    assert s_done.setup_wizard_completed, "Tapping 完成 in SetupWizardActivity must persist setup_wizard_completed=True"
    assert s_done.chinese_mode == "FULL_PINYIN_26"

    # 3. Re-enter SetupWizardActivity from Settings hub -> Step 4 '更多设置 ›' returns to SettingsActivity
    d.open_settings_from_launcher()
    nav.assert_top_activity("SettingsActivity")
    assert nav.tap_text("快速设置向导", pause_s=0.6)
    nav.assert_top_activity("SetupWizardActivity")
    for _ in range(3):
        nav.require_tap_scrolling("下一步", pause_s=0.4)
    assert nav.tap_text("更多设置 ›", pause_s=0.6)
    nav.assert_top_activity("SettingsActivity")

    # 4. ChineseSettingsActivity live switching + Luanxu-only controls visibility + hub summary
    assert nav.tap_text("中文输入", pause_s=0.6)
    nav.assert_top_activity("ChineseSettingsActivity")
    xml_cn_p26 = nav.dump_xml()
    assert not nav.has_text("键位排布风格", xml=xml_cn_p26), "Luanxu grid controls must be hidden in 26-Key mode"
    assert nav.has_text("支持全拼", xml=xml_cn_p26)
    d.checkpoint("chinese_settings_01_pinyin26")

    assert nav.tap_text("百度乱序17拼音", pause_s=0.45)
    xml_cn_lx = nav.dump_xml()
    assert nav.has_text("键位排布风格", xml=xml_cn_lx), "Luanxu grid controls must appear when Luanxu 17 is selected"
    assert nav.has_text("按键上显示韵母映射提示", xml=xml_cn_lx)
    d.checkpoint("chinese_settings_02_luanxu17")

    d.press_back(pause_s=0.5)
    nav.assert_top_activity("SettingsActivity")
    assert nav.has_text("百度乱序17"), "Settings hub summary must update to 百度乱序17"

    assert nav.tap_text("中文输入", pause_s=0.6)
    assert nav.tap_text("26键全拼", pause_s=0.45)
    assert not nav.has_text("键位排布风格"), "Luanxu grid controls must hide again when switching back to 26-Key"
    d.press_back(pause_s=0.5)
    nav.assert_top_activity("SettingsActivity")
    assert nav.has_text("26键全拼"), "Settings hub summary must update back to 26键全拼"

