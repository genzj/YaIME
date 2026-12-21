-- YaIME English 26-key QWERTY candidate filter:
-- 1. Adapts lowercase dictionary candidates to match capitalized (e.g. Hello, The)
--    or ALL-CAPS (e.g. WORLD, GO) input without mangling mixed-case brands (e.g. iPhone)
--    or abbreviation expansions (e.g. JS -> JavaScript, PS -> Photoshop).
-- 2. Guarantees the literal typed input is present as the first candidate whenever
--    it is not already an exact dictionary match (e.g. Jacky, hai, a, I, YaIME),
--    so the user can tap it to confirm out-of-dictionary input.

local function transform_case(cand, seg_input, all_upper, title_cap, start_pos, end_pos)
    if not all_upper and not title_cap then
        return cand
    end
    local text = cand.text
    if not text or #text == 0 then
        return cand
    end
    -- Skip multi-word phrases, digits, or symbols (keep apostrophes/hyphens like Don't, Well-known)
    if text:find("[^%a'%-]") then
        return cand
    end
    -- Preserve candidates that already start with the exact typed prefix
    if text:sub(1, #seg_input) == seg_input then
        return cand
    end
    -- Preserve non-completion abbreviation expansions where text differs from code (e.g. JS -> JavaScript)
    if cand.type ~= "completion" then
        local norm_code = seg_input:gsub("['%-]", ""):lower()
        local norm_text = text:gsub("['%-]", ""):lower()
        if norm_code ~= norm_text then
            return cand
        end
    end

    local converted = nil
    if all_upper then
        local up = text:upper()
        if up ~= text then
            converted = up
        end
    elseif title_cap then
        -- Only capitalize plain lowercase words so mixed-case entries like iPhone/macOS stay intact
        if text:find("^%l") and not text:find("%u") then
            converted = text:gsub("^%l", string.upper)
        end
    end

    if converted then
        return Candidate(cand.type, start_pos, end_pos, converted, cand.comment)
    end
    return cand
end

local function yaime_en_qwerty_filter(input, env)
    local ctx = env.engine.context
    local full_input = ctx.input
    if not full_input or #full_input == 0 then
        for cand in input:iter() do
            yield(cand)
        end
        return
    end

    local seg = ctx.composition:back()
    local start_pos = seg and seg.start or 0
    local end_pos = seg and seg._end or #full_input
    local seg_input = full_input:sub(start_pos + 1, end_pos)
    if #seg_input == 0 then
        seg_input = full_input
        start_pos = 0
        end_pos = #full_input
    end

    local all_upper = (#seg_input >= 2)
        and (seg_input == seg_input:upper())
        and (seg_input:find("%u") ~= nil)
    local title_cap = (not all_upper) and (seg_input:find("^%u") ~= nil)

    local buffered = {}
    local found_exact = false
    local max_scan = 12

    for cand in input:iter() do
        local out = transform_case(cand, seg_input, all_upper, title_cap, start_pos, end_pos)
        if out.text == seg_input then
            found_exact = true
            table.insert(buffered, out)
            break
        end
        table.insert(buffered, out)
        if cand.type == "completion" or #buffered >= max_scan then
            break
        end
    end

    if not found_exact then
        yield(Candidate("raw", start_pos, end_pos, seg_input, ""))
    end
    for _, cand in ipairs(buffered) do
        yield(cand)
    end
    for cand in input:iter() do
        yield(transform_case(cand, seg_input, all_upper, title_cap, start_pos, end_pos))
    end
end

return yaime_en_qwerty_filter
