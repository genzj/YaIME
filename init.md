This project is a modern Android Chinese Input 乱序17拼音 (luanxu 17 pinyin) input method application.

The core of this project uses RIME (https://rime.im/) IME engine. The word library uses the Rime-ICE https://github.com/iDvel/rime-ice.

The input layout can be switched between luanxu 17 pinyin and English (9 keys and 26 keys). Punctuations can also be inputed in each layout. A key can open more punctuation options for the users to choose and input.

The IME should use safe, modern and as much native components as possible. Avoid unsafe or unnecessary libraries.

The rime-ice word lib updates frequently so make sure the architecture can adopt and merge new word lib quickly and easily.

For the first version, we minimize the feature set. Only core features are planned. Optional and aesthetic featureas, such as theme, can be omitted in this version.

Required versions:

1. Input mode (all modes should contain necessary common punctuation):
1.1 Luanxu 17
1.2 English (9 keys or 26 keys, configurable in the settings)
1.3 9 key numkey

2. UI
2.1 Height is configurable with a drag and drop UI to preview the height lively. with a reset button to set the height to default value.
2.2 Click to input, slide up/down to input punctuation quickly, long press to display more letters, punctuation (and then slide and release finger to input)
2.3 Show real pinyin in luanxu 17 pinyin as a hint of the code mapping
2.4 natural and smooth haptic feedback

3. Other
3.1 First version uses Baidu Luanxu 17 pinyin code mapping.

You can add more necessary feature if needed, but keep the minimized feature set rule.

I added screenshots for your reference in the ./ref-screenshots folder. They come from other similar input method apps, but do not directly clone them as we want a modern and new design.
