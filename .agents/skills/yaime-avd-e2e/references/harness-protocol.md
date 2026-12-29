# YaIME Debug Test Harness Protocol & Geometry Reference

## 1. Launching `ImeTestHarnessActivity`

Component: `info.genzj.yaime/info.genzj.yaime.debug.ImeTestHarnessActivity` (debug builds only).

```bash
adb -s emulator-5554 shell am start \
  -n info.genzj.yaime/info.genzj.yaime.debug.ImeTestHarnessActivity \
  --es mode text \
  --ez clear true
```

Supported `mode` values:
- `text`: `TYPE_CLASS_TEXT | TYPE_TEXT_FLAG_MULTI_LINE` (default; triggers Luanxu 17 / English)
- `number`: `TYPE_CLASS_NUMBER`, `IME_ACTION_DONE` (auto-switches to 9-key Numpad)
- `password`: `TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `IME_ACTION_GO` (auto-switches to direct-commit English 26-key bypassing RIME)
- `password_force_ascii`: Password input with `IME_FLAG_FORCE_ASCII` (verifies YaIME stays active via `isAsciiCapable=true`)
- `uri`: `TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_URI`, `IME_ACTION_SEARCH` (stays in Luanxu 17 by default; English uses direct-commit 26-key)
- `email`: `TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_EMAIL_ADDRESS` (auto-switches to direct-commit English 26-key)
- `multi_focus`: Primary + Secondary `EditText` + Submit / Submit+Clear buttons for focus & cursor auto-commit verification

## 2. Broadcast Control Actions

All broadcasts target `-p info.genzj.yaime` and return the current JSON state in `am broadcast` result `data="..."` as well as logging `YAIME_HARNESS state=<json>`.

| Action | Extras | Effect |
|---|---|---|
| `info.genzj.yaime.debug.ACTION_QUERY_STATE` | none | Returns live JSON state snapshot |
| `info.genzj.yaime.debug.ACTION_CLEAR` | none | Clears `EditText`, refocuses, ensures IME visible |
| `info.genzj.yaime.debug.ACTION_SHOW_IME` | none | Focuses `EditText` and requests soft keyboard |
| `info.genzj.yaime.debug.ACTION_SET_TEXT` | `--es text <str>`, `--ei cursor <idx>`, `--ez clear_secondary true\|false` | Seeds text and cursor position directly |
| `info.genzj.yaime.debug.ACTION_QUERY_CHAR_POS` | `--ei offset <idx>` | Returns screen `(x, y)` of character offset in primary `EditText` |
| `info.genzj.yaime.debug.ACTION_SET_CLIPBOARD` | `--es text <str>`, `--ez sensitive true\|false` | Copies item to system clipboard (supports `EXTRA_IS_SENSITIVE`) |
| `info.genzj.yaime.debug.ACTION_SET_PREF` | `grid_style`, `finals_hint`, `english_mode`, `english_auto_cap`, `ui_label_language`, `height_portrait_dp`, `theme_id`, `theme_appearance_mode`, `haptic_enabled`, `haptic_strength`, `haptic_theme`, `haptic_classic_duration`, `reset_emoji_freq`, `clipboard_ttl_days`, `reset_clipboard`, `seed_clipboard_active`, `seed_clipboard_pinned`, `seed_clipboard_age_days` | Updates `ImePreferences` / debug fixtures live (immediately reflected by `YaImeService`) |
| `info.genzj.yaime.debug.ACTION_OPEN_HEIGHT_PREVIEW` | none | Launches internal `HeightPreviewActivity` without requiring `exported="true"` |
| `info.genzj.yaime.debug.ACTION_OPEN_THEME_SETTINGS` | `--ez preview_dark`, `--ei preview_scene` | Launches `ThemeSettingsActivity` with optional preview configuration |
| `info.genzj.yaime.debug.ACTION_OPEN_HAPTIC_SETTINGS` | none | Launches `HapticSettingsActivity` |

## 3. Telemetry JSON Schema

Parsed into `yaime_e2e.driver.models.HarnessState`:

```json
{
  "mode": "text",
  "text": "中国",
  "selStart": 2,
  "selEnd": 2,
  "imeVisible": true,
  "imeInsetPx": 980,
  "navBarInsetPx": 63,
  "statusBarInsetPx": 118,
  "screenW": 1080,
  "screenH": 2400,
  "density": 2.625,
  "gridStyle": "UNIFORM_6COL",
  "finalsHint": true,
  "englishMode": "QWERTY_26",
  "englishAutoCap": true,
  "uiLabelLanguage": "FOLLOW_INPUT_LAYOUT",
  "heightPortraitDp": 268,
  "themeId": "default",
  "themeAppearanceMode": "FOLLOW_SYSTEM",
  "hapticEnabled": true,
  "hapticStrength": "MEDIUM",
  "hapticTheme": "CRISP",
  "hapticClassicDuration": "MEDIUM",
  "clipboardTtlDays": 7,
  "clipboardActiveCount": 0,
  "clipboardPinnedCount": 0,
  "clipboardActiveTop": "",
  "clipboardPinnedTop": "",
  "secondaryText": "",
  "focusedField": "primary",
  "lastSubmittedText": "",
  "primaryRect": [0, 0, 0, 0],
  "secondaryRect": [0, 0, 0, 0],
  "submitRect": [0, 0, 0, 0],
  "submitClearRect": [0, 0, 0, 0]
}
```

## 4. Dynamic Screen Coordinate Math

Never hardcode screen coordinates; derive them from live `HarnessState` via `yaime_e2e.driver.gestures.GestureController` and Page Objects in `yaime_e2e.helpers.panels`:
- `ime_top = screenH - imeInsetPx`
- `candidate_bar_h = int(58 * density)` (fixed top strip height in `YaImeService`)
- `deck_h = int(heightPortraitDp * density)`
- `deck_top = ime_top + candidate_bar_h` (when inline height resize bar is closed)
- Inside `KeyboardView`, keys occupy `[4dp .. screenW - 4dp]` horizontally and `[deck_top + 4dp .. deck_top + deck_h - 4dp]` vertically using normalized `[0..1]` key bounds from `LAYOUT_MAPS` in `tests/e2e/src/yaime_e2e/driver/layouts.py`.

## 5. Layout Keys Available in `yaime_e2e` (`LAYOUT_MAPS`)

- `luanxu17_uniform`: `h, s, z, b, x, m, l, d, y, w, j, n, c, q, g, f, t, backspace, 123, sym, comma, space, lang, enter`
- `luanxu17_split`: same 17 keys + `backspace, p0, p1, p2, p3, 123, sym, space, lang, enter`
- `en_qwerty26`: `a..z, shift, backspace, 123, sym, comma, space, period, lang, enter`
- `en_t9`: `p0..p3, 1..9, backspace, shift, sym, 123, lang, space, enter`
- `numpad9`: `+, -, *, /, 0..9, ., space, backspace, sym, return, enter`
