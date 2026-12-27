#!/usr/bin/env python3
"""
Host-side verification script for YaIME Rime-ICE overlay schemas.
Stages upstream rime-ice + yaime-overlay, runs rime_deployer --build,
and verifies candidate outputs + real pinyin comments via host librime.
"""
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
UPSTREAM = ROOT / "rime-data" / "upstream-rime-ice"
OVERLAY = ROOT / "rime-data" / "yaime-overlay"

CPP_VERIFIER = r"""
#include <rime_api.h>
#include <cstring>
#include <iostream>
#include <set>
#include <string>
#include <tuple>
#include <vector>

struct TestCase {
    std::string schema;
    std::string keys;
    std::string expected_text;
    std::string expected_comment_substr;
};

struct OddLengthRegressionCase {
    std::string label;
    std::string keys;
    int trailing_backspaces;
    std::set<std::string> allowed_leading_syllables;
    std::string required_single_char;
    std::string expected_top_text;
};

int utf8_codepoint_count(const std::string& s) {
    int count = 0;
    for (unsigned char c : s) {
        if ((c & 0xC0) != 0x80) count++;
    }
    return count;
}

int main(int argc, char** argv) {
    if (argc < 3) {
        std::cerr << "Usage: verifier <shared_dir> <user_dir>\n";
        return 2;
    }
    RimeApi* api = rime_get_api();
    RIME_STRUCT(RimeTraits, traits);
    traits.shared_data_dir = argv[1];
    traits.user_data_dir = argv[2];
    traits.distribution_name = "YaIME-Test";
    traits.distribution_code_name = "yaime-test";
    traits.distribution_version = "0.1.0";
    traits.app_name = "rime.yaime_test";
    traits.min_log_level = 2; // ERROR only
    traits.log_dir = "";

    bool full_check = true;
    if (argc >= 4 && std::string(argv[3]) == "--no-full-check") {
        full_check = false;
    }
    api->setup(&traits);
    api->initialize(&traits);
    if (api->start_maintenance(full_check ? True : False)) {
        api->join_maintenance_thread();
    }

    RimeSessionId sid = api->create_session();
    if (!sid) {
        std::cerr << "Failed to create Rime session\n";
        api->finalize();
        return 1;
    }

    std::vector<TestCase> tests = {
        // Baidu Luanxu 17 Pinyin checks
        {"yaime_luanxu17", "ztgm", "中国", "zhong guo"},
        {"yaime_luanxu17", "bl", "白", "bai"},
        {"yaime_luanxu17", "ql", "爱", "ai"},       // zero-initial Q~ + ai(L)
        {"yaime_luanxu17", "qn", "安", "an"},       // zero-initial Q~ + an(N)
        {"yaime_luanxu17", "qt", "二", "er"},       // zero-initial Q~ + er(T)
        {"yaime_luanxu17", "jd", "居", "ju"},       // j + u(D)
        {"yaime_luanxu17", "jx", "卷", "juan"},     // j + uan(X)
        {"yaime_luanxu17", "lx", "绿", "lü"},       // l + v(X) -> formatted ü
        {"yaime_luanxu17", "hsyy", "拼音", "pin yin"}, // p(H)+in(S) y(Y)+in(S) -> wait: hs + ys!
        // YaIME extras overlay: stacked/novelty chars (repeated pinyin + descriptive opencc/others style)
        {"yaime_luanxu17", "ltltlt", "龘", "long long long"},
        {"yaime_luanxu17", "ltlt", "龖", "long long"},
        {"yaime_luanxu17", "lglglg", "靐", "lei lei lei"},
        {"yaime_luanxu17", "nfnfnf", "犇", "niu niu niu"},
        {"yaime_luanxu17", "yzyzyz", "羴", "yang yang yang"},
        {"yaime_luanxu17", "ydydyd", "鱻", "yu yu yu"},
        {"yaime_luanxu17", "xzxzxz", "尛", "xiao xiao xiao"},
        {"yaime_luanxu17", "mngwxz", "尛", "san ge xiao"},
        {"yaime_luanxu17", "mngwlt", "龘", "san ge long"},
        {"yaime_luanxu17", "lcgwlt", "龖", "liang ge long"},
        {"yaime_luanxu17", "mjgwsc", "㵘", "si ge shui"},
        {"yaime_luanxu17", "bdyb", "嫑", "bu yao"},
        {"yaime_luanxu17", "gtfd", "巭", "gong fu"},
        {"yaime_luanxu17", "dldl", "槑", "dai dai"},
        {"yaime_luanxu17", "swsjdd", "°C", "she shi du"},
        {"yaime_luanxu17", "jhhb", "+", "jia hao"},
        // English 9-key T9 checks
        {"yaime_en_t9", "43556", "hello", ""},
        {"yaime_en_t9", "96753", "world", ""},
        // English 26-key QWERTY checks (in-dict, capitalized, ALL-CAPS, and OOV literal candidates)
        {"yaime_en_qwerty", "android", "android", ""},
        {"yaime_en_qwerty", "Jacky", "Jacky", ""},
        {"yaime_en_qwerty", "jacky", "jacky", ""},
        {"yaime_en_qwerty", "asdfg", "asdfg", ""},
        {"yaime_en_qwerty", "YaIME", "YaIME", ""},
        {"yaime_en_qwerty", "hai", "hai", ""},
        {"yaime_en_qwerty", "hai", "hail", ""},
        {"yaime_en_qwerty", "Jacki", "Jacki", ""},
        {"yaime_en_qwerty", "Jacki", "Jackie", ""},
        {"yaime_en_qwerty", "a", "a", ""},
        {"yaime_en_qwerty", "I", "I", ""},
        {"yaime_en_qwerty", "Hello", "Hello", ""},
        {"yaime_en_qwerty", "The", "The", ""},
        {"yaime_en_qwerty", "WORLD", "WORLD", ""},
        {"yaime_en_qwerty", "JS", "JavaScript", ""},
        {"yaime_en_qwerty", "iPhone", "iPhone", ""},
    };
    // Fix pinyin test case: p(H)+in(S) + y(Y)+in(S) = hsys
    tests[8].keys = "hsys";

    int failures = 0;
    std::string current_schema;
    for (const auto& tc : tests) {
        if (current_schema != tc.schema) {
            if (!api->select_schema(sid, tc.schema.c_str())) {
                std::cerr << "[FAIL] Could not select schema: " << tc.schema << "\n";
                failures++;
                continue;
            }
            current_schema = tc.schema;
        }
        api->clear_composition(sid);
        api->simulate_key_sequence(sid, tc.keys.c_str());

        RIME_STRUCT(RimeContext, ctx);
        bool found = false;
        int matched_index = -1;
        std::string matched_comment;
        std::vector<std::string> top_preview;
        if (api->get_context(sid, &ctx)) {
            RimeCandidateListIterator it;
            if (api->candidate_list_begin(sid, &it)) {
                int count = 0;
                while (api->candidate_list_next(&it) && count < 30) {
                    std::string text = it.candidate.text ? it.candidate.text : "";
                    std::string comment = it.candidate.comment ? it.candidate.comment : "";
                    if (count < 6) {
                        top_preview.push_back(text + "(" + comment + ")");
                    }
                    if (text == tc.expected_text) {
                        if (tc.expected_comment_substr.empty() ||
                            comment.find(tc.expected_comment_substr) != std::string::npos) {
                            found = true;
                            matched_index = count;
                            matched_comment = comment;
                            break;
                        }
                    }
                    count++;
                }
                api->candidate_list_end(&it);
            }
            api->free_context(&ctx);
        }

        if (found && tc.schema == "yaime_en_qwerty" && matched_index >= 0) {
            bool selected = api->select_candidate(sid, static_cast<size_t>(matched_index));
            RIME_STRUCT(RimeCommit, commit);
            std::string committed;
            if (api->get_commit(sid, &commit)) {
                committed = commit.text ? commit.text : "";
                api->free_commit(&commit);
            }
            const char* remaining = api->get_input(sid);
            std::string rem = remaining ? remaining : "";
            if (!selected || committed != tc.expected_text || !rem.empty()) {
                std::cerr << "[FAIL] " << tc.schema << " '" << tc.keys
                          << "' select_candidate(" << matched_index << ") -> selected=" << selected
                          << " committed='" << committed << "' remaining='" << rem << "'\n";
                failures++;
                continue;
            }
        }

        if (found) {
            std::cout << "[PASS] " << tc.schema << " '" << tc.keys << "' -> "
                      << tc.expected_text << " [" << matched_comment << "]\n";
        } else {
            std::cerr << "[FAIL] " << tc.schema << " '" << tc.keys << "' expected '"
                      << tc.expected_text << "' (comment~'" << tc.expected_comment_substr
                      << "'). Top candidates: ";
            for (const auto& p : top_preview) std::cerr << p << " ";
            std::cerr << "\n";
            failures++;
        }
    }

    // Issue #1 regressions: odd-length / BackSpace multi-syllable Luanxu 17 inputs
    // must NOT mis-segment interior keys into 1-key abbrevs (no spurious leading syllables
    // and single-character candidates must remain available within top 150 candidates).
    if (!api->select_schema(sid, "yaime_luanxu17")) {
        std::cerr << "[FAIL] Could not select yaime_luanxu17 for regression suite\n";
        failures++;
    } else {
        std::vector<OddLengthRegressionCase> regressions = {
            {"bdhbsm + BackSpace (bdhbs)", "bdhbsm", 1, {"bu"}, "不", "不好说"},
            {"ztgm + BackSpace (ztg)", "ztgm", 1, {"zhong"}, "中", "中国"},
            {"hlsj + BackSpace (hls)", "hlsj", 1, {"hai", "pai"}, "还", "还是"},
            {"njh (mid-typing ni/ri + h)", "njh", 0, {"ni", "ri"}, "你", ""},
            {"mwn (mid-typing se/me + n)", "mwn", 0, {"se", "me"}, "色", ""},
        };
        for (const auto& rc : regressions) {
            api->clear_composition(sid);
            api->simulate_key_sequence(sid, rc.keys.c_str());
            for (int i = 0; i < rc.trailing_backspaces; ++i) {
                api->process_key(sid, 0xff08, 0);
            }
            RIME_STRUCT(RimeContext, ctx);
            std::set<std::string> observed_leads;
            std::string top_text;
            bool found_single = false;
            int single_count = 0;
            int total = 0;
            if (api->get_context(sid, &ctx)) {
                RimeCandidateListIterator it;
                if (api->candidate_list_begin(sid, &it)) {
                    while (api->candidate_list_next(&it) && total < 150) {
                        std::string text = it.candidate.text ? it.candidate.text : "";
                        std::string comment = it.candidate.comment ? it.candidate.comment : "";
                        if (total == 0) top_text = text;
                        if (utf8_codepoint_count(text) == 1) {
                            single_count++;
                            if (text == rc.required_single_char) found_single = true;
                        }
                        auto sp = comment.find(' ');
                        std::string lead = sp == std::string::npos ? comment : comment.substr(0, sp);
                        if (!lead.empty()) observed_leads.insert(lead);
                        total++;
                    }
                    api->candidate_list_end(&it);
                }
                api->free_context(&ctx);
            }

            bool leads_ok = !observed_leads.empty();
            for (const auto& l : observed_leads) {
                if (!rc.allowed_leading_syllables.count(l)) {
                    leads_ok = false;
                    break;
                }
            }
            bool top_ok = rc.expected_top_text.empty() || top_text == rc.expected_top_text;
            if (leads_ok && found_single && single_count > 0 && top_ok) {
                std::cout << "[PASS] regression " << rc.label << " (total=" << total
                          << ", single=" << single_count << ", top=" << top_text << ")\n";
            } else {
                std::cerr << "[FAIL] regression " << rc.label << ": top='" << top_text
                          << "' single_count=" << single_count
                          << " found_required_single(" << rc.required_single_char << ")=" << found_single
                          << " observed_leads={";
                for (const auto& l : observed_leads) std::cerr << l << " ";
                std::cerr << "}\n";
                failures++;
            }
        }

        // Issue #27 Option B checks: incomplete single/odd Luanxu 17 keys must expose
        // expected high-frequency top candidates ('d' -> "的", 'wxd' -> "我的").
        std::vector<std::pair<std::string, std::string>> option_b_top_cases = {
            {"d", "的"},
            {"wxd", "我的"},
        };
        for (const auto& [keys, expected_top] : option_b_top_cases) {
            api->clear_composition(sid);
            api->simulate_key_sequence(sid, keys.c_str());
            std::string top_text;
            RimeCandidateListIterator it = {};
            if (api->candidate_list_begin(sid, &it)) {
                if (api->candidate_list_next(&it) && it.candidate.text) {
                    top_text = it.candidate.text;
                }
                api->candidate_list_end(&it);
            }
            if (top_text == expected_top) {
                std::cout << "[PASS] issue27 option-b top candidate '" << keys << "' -> " << top_text << "\n";
            } else {
                std::cerr << "[FAIL] issue27 option-b '" << keys << "' expected top '"
                          << expected_top << "', got '" << top_text << "'\n";
                failures++;
            }
        }
        // Low-weight overlay invariant: ordinary words in base/ext MUST rank ahead of yaime_extras entries.
        std::vector<std::tuple<std::string, std::string, std::string>> weight_checks = {
            {"bdyb", "不要", "嫑"},
            {"gtfd", "功夫", "巭"},
            {"dldl", "呆呆", "槑"},
            {"swsjdd", "摄氏度", "°C"},
            {"jhhb", "加号", "+"},
        };
        for (const auto& [keys, expected_primary, overlay_cand] : weight_checks) {
            api->clear_composition(sid);
            api->simulate_key_sequence(sid, keys.c_str());
            int primary_idx = -1;
            int overlay_idx = -1;
            RimeCandidateListIterator it = {};
            if (api->candidate_list_begin(sid, &it)) {
                int i = 0;
                while (api->candidate_list_next(&it) && i < 60) {
                    std::string t = it.candidate.text ? it.candidate.text : "";
                    if (t == expected_primary && primary_idx == -1) primary_idx = i;
                    if (t == overlay_cand && overlay_idx == -1) overlay_idx = i;
                    i++;
                }
                api->candidate_list_end(&it);
            }
            if (primary_idx >= 0 && overlay_idx > primary_idx) {
                std::cout << "[PASS] overlay weight '" << keys << "': '" << expected_primary
                          << "'(idx=" << primary_idx << ") > '" << overlay_cand
                          << "'(idx=" << overlay_idx << ")\n";
            } else {
                std::cerr << "[FAIL] overlay weight '" << keys << "': expected '" << expected_primary
                          << "' before '" << overlay_cand << "', got primary_idx=" << primary_idx
                          << " overlay_idx=" << overlay_idx << "\n";
                failures++;
            }
        }
        // For weight-0 others.dict.yaml descriptive phrases (e.g. 三个小), verify both sit in top 2
        {
            api->clear_composition(sid);
            api->simulate_key_sequence(sid, "mngwxz");
            int idx_phrase = -1, idx_char = -1;
            RimeCandidateListIterator it = {};
            if (api->candidate_list_begin(sid, &it)) {
                int i = 0;
                while (api->candidate_list_next(&it) && i < 10) {
                    std::string t = it.candidate.text ? it.candidate.text : "";
                    if (t == "三个小" && idx_phrase == -1) idx_phrase = i;
                    if (t == "尛" && idx_char == -1) idx_char = i;
                    i++;
                }
                api->candidate_list_end(&it);
            }
            if (idx_phrase >= 0 && idx_phrase <= 1 && idx_char >= 0 && idx_char <= 1) {
                std::cout << "[PASS] overlay tie 'mngwxz': '三个小'(idx=" << idx_phrase
                          << "), '尛'(idx=" << idx_char << ")\n";
            } else {
                std::cerr << "[FAIL] overlay tie 'mngwxz': '三个小'(idx=" << idx_phrase
                          << "), '尛'(idx=" << idx_char << ")\n";
                failures++;
            }
        }
    }

    // User dictionary deletion check: create a custom user phrase ("钟果" via ztgm -> 钟 + 果),
    // verify it rises to candidate 0, then delete it via delete_candidate() and verify it is gone.
    if (api->select_schema(sid, "yaime_luanxu17")) {
        auto find_cand = [&](const std::string& target) -> int {
            RimeCandidateListIterator it = {};
            int idx = -1;
            if (api->candidate_list_begin(sid, &it)) {
                int i = 0;
                while (api->candidate_list_next(&it) && i < 150) {
                    std::string t = it.candidate.text ? it.candidate.text : "";
                    if (t == target) {
                        idx = i;
                        break;
                    }
                    i++;
                }
                api->candidate_list_end(&it);
            }
            return idx;
        };

        api->clear_composition(sid);
        api->simulate_key_sequence(sid, "ztgm");
        int idx_zhong = find_cand("钟");
        bool created = false;
        if (idx_zhong >= 0 && api->select_candidate(sid, static_cast<size_t>(idx_zhong))) {
            int idx_guo = find_cand("果");
            if (idx_guo >= 0 && api->select_candidate(sid, static_cast<size_t>(idx_guo))) {
                RIME_STRUCT(RimeCommit, commit);
                if (api->get_commit(sid, &commit)) {
                    created = (commit.text && std::string(commit.text) == "钟果");
                    api->free_commit(&commit);
                }
            }
        }

        if (!created) {
            std::cerr << "[FAIL] user_dict delete test: failed to create user phrase '钟果'\n";
            failures++;
        } else {
            api->clear_composition(sid);
            api->simulate_key_sequence(sid, "ztgm");
            int idx_user = find_cand("钟果");
            if (idx_user < 0) {
                std::cerr << "[FAIL] user_dict delete test: created phrase '钟果' not found on retype\n";
                failures++;
            } else {
                Bool deleted = api->delete_candidate(sid, static_cast<size_t>(idx_user));
                int after_immediate = find_cand("钟果");
                api->clear_composition(sid);
                api->simulate_key_sequence(sid, "ztgm");
                int after_retype = find_cand("钟果");
                if (deleted && after_immediate == -1 && after_retype == -1) {
                    std::cout << "[PASS] user_dict delete_candidate removed '钟果' (was idx=" << idx_user << ")\n";
                } else {
                    std::cerr << "[FAIL] user_dict delete_candidate: deleted=" << deleted
                              << " immediate=" << after_immediate << " retype=" << after_retype << "\n";
                    failures++;
                }
            }
        }
    }

    api->destroy_session(sid);
    api->finalize();
    return failures == 0 ? 0 : 1;
}
"""


def stage_rime_dir(target: Path) -> None:
    if not UPSTREAM.exists():
        raise RuntimeError(f"Upstream rime-ice missing at {UPSTREAM}")
    for rel in ("cn_dicts", "en_dicts", "opencc", "lua"):
        src = UPSTREAM / rel
        if src.exists():
            shutil.copytree(src, target / rel, dirs_exist_ok=True)
    # Match app/build.gradle.kts prepareRimeAssets exclusions
    for excluded in ("cn_dicts/tencent.dict.yaml", "cn_dicts/41448.dict.yaml"):
        excluded_path = target / excluded
        if excluded_path.exists():
            excluded_path.unlink()
    for rel in (
        "default.yaml",
        "rime_ice.dict.yaml",
        "melt_eng.dict.yaml",
        "symbols_v.yaml",
        "custom_phrase.txt",
    ):
        src = UPSTREAM / rel
        if src.exists():
            shutil.copy2(src, target / rel)
    shutil.copytree(OVERLAY, target, dirs_exist_ok=True)


def prune_raw_dict_sources(shared_dir: Path) -> None:
    for dir_name in ("cn_dicts", "en_dicts"):
        d = shared_dir / dir_name
        if d.exists():
            shutil.rmtree(d)
    for f in shared_dir.glob("*.dict.yaml"):
        f.unlink()


def main() -> int:
    with tempfile.TemporaryDirectory(prefix="yaime_rime_verify_") as tmp:
        tmp_path = Path(tmp)
        shared_dir = tmp_path / "shared"
        user_dir = tmp_path / "user"
        shared_dir.mkdir()
        user_dir.mkdir()

        stage_rime_dir(shared_dir)
        # Copy default.custom.yaml into user_dir as well (standard Rime deploy layout)
        shutil.copy2(OVERLAY / "default.custom.yaml", user_dir / "default.custom.yaml")

        print("Running rime_deployer --build ...")
        dep = subprocess.run(
            ["rime_deployer", "--build", str(user_dir), str(shared_dir)],
            capture_output=True,
            text=True,
        )
        if dep.returncode != 0:
            print(dep.stdout)
            print(dep.stderr, file=sys.stderr)
            print("rime_deployer failed!", file=sys.stderr)
            return dep.returncode

        compiler = shutil.which("g++") or shutil.which("clang++")
        if not compiler:
            print("No C++ compiler on host; rime_deployer succeeded, skipping live query assertions.")
            return 0

        src_cpp = tmp_path / "verifier.cpp"
        bin_path = tmp_path / "verifier"
        src_cpp.write_text(CPP_VERIFIER, encoding="utf-8")
        comp = subprocess.run(
            [compiler, "-std=c++17", str(src_cpp), "-lrime", "-o", str(bin_path)],
            capture_output=True,
            text=True,
        )
        if comp.returncode != 0:
            print(comp.stderr, file=sys.stderr)
            return comp.returncode

        print("Running live librime schema assertions (with raw dict sources present) ...")
        res = subprocess.run([str(bin_path), str(shared_dir), str(user_dir)])
        if res.returncode != 0:
            return res.returncode

        # Verify runtime works identically after raw dict sources are pruned (matching RimeAssetManager)
        prune_raw_dict_sources(shared_dir)
        assert not (shared_dir / "cn_dicts").exists()
        assert not (shared_dir / "en_dicts").exists()
        assert not list(shared_dir.glob("*.dict.yaml"))
        print("Running live librime schema assertions (after pruning raw dict sources, fullCheck=false) ...")
        res2 = subprocess.run([str(bin_path), str(shared_dir), str(user_dir), "--no-full-check"])
        return res2.returncode


if __name__ == "__main__":
    sys.exit(main())
