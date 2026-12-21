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
- `uri`: `TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_URI`, `IME_ACTION_SEARCH` (direct-commit English 26-key)

## 2. Broadcast Control Actions

All broadcasts target `-p info.genzj.yaime` and return the current JSON state in `am broadcast` result `data="..."` as well as logging `YAIME_HARNESS state=<json>`.

| Action | Extras | Effect |
|---|---|---|
| `info.genzj.yaime.debug.ACTION_QUERY_STATE` | none | Returns live JSON state snapshot |
| `info.genzj.yaime.debug.ACTION_CLEAR` | none | Clears `EditText`, refocuses, ensures IME visible |
| `info.genzj.yaime.debug.ACTION_SHOW_IME` | none | Focuses `EditText` and requests soft keyboard |
| `info.genzj.yaime.debug.ACTION_SET_PREF` | `--es grid_style UNIFORM_6COL\|SPLIT_3X3`<br>`--ez finals_hint true\|false`<br>`--es english_mode QWERTY_26\|T9_9`<br>`--ei height_portrait_dp <180..420>`<br>`--ez haptic_enabled true\|false` | Updates `ImePreferences` live (immediately reflected by `YaImeService`) |
| `info.genzj.yaime.debug.ACTION_OPEN_HEIGHT_PREVIEW` | none | Launches internal `HeightPreviewActivity` without requiring `exported="true"` |

## 3. Telemetry JSON Schema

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
  "heightPortraitDp": 268
}
```

## 4. Dynamic Screen Coordinate Math

Never hardcode screen coordinates; derive them from live `HarnessState`:
- `ime_top = screenH - imeInsetPx`
- `candidate_bar_h = int(58 * density)` (fixed top strip height in `YaImeService`)
- `deck_h = int(heightPortraitDp * density)`
- `deck_top = ime_top + candidate_bar_h` (when inline height resize bar is closed)
- Inside `KeyboardView`, keys occupy `[4dp .. screenW - 4dp]` horizontally and `[deck_top + 4dp .. deck_top + deck_h - 4dp]` vertically using normalized `[0..1]` key bounds from `LAYOUT_MAPS` in `scripts/avd_driver.py`.

## 5. Layout Keys Available in `AvdImeDriver`

- `luanxu17_uniform`: `h, s, z, b, x, m, l, d, y, w, j, n, c, q, g, f, t, backspace, 123, sym, comma, space, lang, enter`
- `luanxu17_split`: same 17 keys + `backspace, p0, p1, p2, p3, 123, sym, space, lang, enter`
- `en_qwerty26`: `a..z, shift, backspace, 123, sym, comma, space, period, lang, enter`
- `en_t9`: `p0..p3, 1..9, backspace, shift, sym, 123, lang, space, enter`
- `numpad9`: `+, -, *, /, 0..9, ., space, backspace, sym, return, enter`
