#include "rime_runner.hpp"

#include <rime_api.h>

#include <iostream>
#include <map>
#include <set>
#include <stdexcept>
#include <string>
#include <vector>

namespace yaime::verify {
namespace {

constexpr int kBackSpaceKeysym = 0xff08;

class RimeGuard {
   public:
    explicit RimeGuard(RimeApi* api) : api_(api) {}
    RimeGuard(const RimeGuard&) = delete;
    RimeGuard& operator=(const RimeGuard&) = delete;
    ~RimeGuard() {
        if (api_ != nullptr) {
            api_->finalize();
        }
    }

   private:
    RimeApi* api_;
};

class SessionGuard {
   public:
    SessionGuard(RimeApi* api, RimeSessionId sid) : api_(api), sid_(sid) {}
    SessionGuard(const SessionGuard&) = delete;
    SessionGuard& operator=(const SessionGuard&) = delete;
    ~SessionGuard() {
        if (api_ != nullptr && sid_ != 0) {
            api_->destroy_session(sid_);
        }
    }
    [[nodiscard]] RimeSessionId get() const { return sid_; }

   private:
    RimeApi* api_;
    RimeSessionId sid_;
};

class ContextGuard {
   public:
    ContextGuard(RimeApi* api, RimeSessionId sid) : api_(api) {
        RIME_STRUCT_INIT(RimeContext, ctx_);
        valid_ = (api_->get_context(sid, &ctx_) == True);
    }
    ContextGuard(const ContextGuard&) = delete;
    ContextGuard& operator=(const ContextGuard&) = delete;
    ~ContextGuard() {
        if (valid_) {
            api_->free_context(&ctx_);
        }
    }
    [[nodiscard]] bool valid() const { return valid_; }

   private:
    RimeApi* api_;
    RimeContext ctx_{};
    bool valid_ = false;
};

class CommitGuard {
   public:
    CommitGuard(RimeApi* api, RimeSessionId sid) : api_(api) {
        RIME_STRUCT_INIT(RimeCommit, commit_);
        valid_ = (api_->get_commit(sid, &commit_) == True);
    }
    CommitGuard(const CommitGuard&) = delete;
    CommitGuard& operator=(const CommitGuard&) = delete;
    ~CommitGuard() {
        if (valid_) {
            api_->free_commit(&commit_);
        }
    }
    [[nodiscard]] bool valid() const { return valid_; }
    [[nodiscard]] std::string text() const {
        return (valid_ && commit_.text != nullptr) ? std::string(commit_.text) : std::string();
    }

   private:
    RimeApi* api_;
    RimeCommit commit_{};
    bool valid_ = false;
};

class CandidateIterGuard {
   public:
    CandidateIterGuard(RimeApi* api, RimeSessionId sid) : api_(api) {
        active_ = (api_->candidate_list_begin(sid, &iter_) == True);
    }
    CandidateIterGuard(const CandidateIterGuard&) = delete;
    CandidateIterGuard& operator=(const CandidateIterGuard&) = delete;
    ~CandidateIterGuard() {
        if (active_) {
            api_->candidate_list_end(&iter_);
        }
    }
    [[nodiscard]] bool active() const { return active_; }
    [[nodiscard]] bool next() { return active_ && (api_->candidate_list_next(&iter_) == True); }
    [[nodiscard]] std::string text() const {
        return iter_.candidate.text != nullptr ? std::string(iter_.candidate.text) : std::string();
    }
    [[nodiscard]] std::string comment() const {
        return iter_.candidate.comment != nullptr ? std::string(iter_.candidate.comment)
                                                  : std::string();
    }

   private:
    RimeApi* api_;
    RimeCandidateListIterator iter_{};
    bool active_ = false;
};

class Runner {
   public:
    Runner(RimeApi* api, RimeSessionId sid, const RunOptions& options)
        : api_(api), sid_(sid), options_(options) {}

    RunSummary Execute(const CaseSuite& suite) {
        for (const auto& tc : suite.candidate_cases) {
            RunCandidate(tc);
        }
        for (const auto& rc : suite.regression_cases) {
            RunRegression(rc);
        }
        for (const auto& oc : suite.order_cases) {
            RunOrder(oc);
        }
        for (const auto& tc : suite.top_co_present_cases) {
            RunTopCoPresent(tc);
        }
        for (const auto& uc : suite.user_dict_delete_cases) {
            RunUserDictDelete(uc);
        }
        return summary_;
    }

   private:
    bool MatchesFilters(const std::string& schema, const std::string& label,
                        const std::string& keys) const {
        if (!options_.schema_filter.empty() && schema != options_.schema_filter) {
            return false;
        }
        if (!options_.text_filter.empty() &&
            label.find(options_.text_filter) == std::string::npos &&
            keys.find(options_.text_filter) == std::string::npos) {
            return false;
        }
        return true;
    }

    bool EnsureSchema(const std::string& schema) {
        if (current_schema_ == schema) {
            return true;
        }
        if (api_->select_schema(sid_, schema.c_str()) != True) {
            std::cerr << "[FAIL] Could not select schema: " << schema << "\n";
            summary_.failed++;
            current_schema_.clear();
            return false;
        }
        current_schema_ = schema;
        return true;
    }

    int FindCandidateIndex(const std::string& target, int window) const {
        CandidateIterGuard it(api_, sid_);
        if (!it.active()) {
            return -1;
        }
        int idx = 0;
        while (it.next() && idx < window) {
            if (it.text() == target) {
                return idx;
            }
            idx++;
        }
        return -1;
    }

    void RunCandidate(const CandidateCase& tc) {
        if (!MatchesFilters(tc.schema, tc.label, tc.keys)) {
            summary_.skipped++;
            return;
        }
        if (!EnsureSchema(tc.schema)) {
            return;
        }

        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, tc.keys.c_str());

        bool found = false;
        int matched_index = -1;
        std::string matched_comment;
        std::vector<std::string> top_preview;

        {
            ContextGuard ctx(api_, sid_);
            if (ctx.valid()) {
                CandidateIterGuard it(api_, sid_);
                int idx = 0;
                while (it.next() && idx < tc.window) {
                    const std::string text = it.text();
                    const std::string comment = it.comment();
                    if (idx < 6) {
                        std::string preview = text;
                        preview.reserve(text.size() + comment.size() + 2);
                        preview += '(';
                        preview += comment;
                        preview += ')';
                        top_preview.push_back(std::move(preview));
                    }
                    const bool within_rank = !tc.max_rank.has_value() || idx <= *tc.max_rank;
                    if (within_rank && text == tc.expected_text &&
                        (tc.expected_comment_substr.empty() ||
                         comment.find(tc.expected_comment_substr) != std::string::npos)) {
                        found = true;
                        matched_index = idx;
                        matched_comment = comment;
                        break;
                    }
                    idx++;
                }
            }
        }

        if (found && tc.verify_commit && matched_index >= 0) {
            const bool selected =
                (api_->select_candidate(sid_, static_cast<size_t>(matched_index)) == True);
            const CommitGuard commit(api_, sid_);
            const std::string committed = commit.text();
            const char* remaining_raw = api_->get_input(sid_);
            const std::string remaining = remaining_raw != nullptr ? remaining_raw : "";
            if (!selected || committed != tc.expected_text || !remaining.empty()) {
                std::cerr << "[FAIL] " << tc.label << " select_candidate(" << matched_index
                          << ") -> selected=" << selected << " committed='" << committed
                          << "' remaining='" << remaining << "'\n";
                summary_.failed++;
                return;
            }
        }

        if (found) {
            std::cout << "[PASS] " << tc.schema << " '" << tc.keys << "' -> " << tc.expected_text
                      << " [" << matched_comment << "] (idx=" << matched_index << ")\n";
            summary_.passed++;
        } else {
            std::cerr << "[FAIL] " << tc.label << " expected '" << tc.expected_text << "'";
            if (!tc.expected_comment_substr.empty()) {
                std::cerr << " (comment~'" << tc.expected_comment_substr << "')";
            }
            if (tc.max_rank.has_value()) {
                std::cerr << " (max_rank=" << *tc.max_rank << ")";
            }
            std::cerr << ". Top candidates: ";
            for (const auto& preview : top_preview) {
                std::cerr << preview << " ";
            }
            std::cerr << "\n";
            summary_.failed++;
        }
    }

    void RunRegression(const RegressionCase& rc) {
        if (!MatchesFilters(rc.schema, rc.label, rc.keys)) {
            summary_.skipped++;
            return;
        }
        if (!EnsureSchema(rc.schema)) {
            return;
        }

        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, rc.keys.c_str());
        for (int i = 0; i < rc.trailing_backspaces; ++i) {
            api_->process_key(sid_, kBackSpaceKeysym, 0);
        }

        std::set<std::string> observed_leads;
        std::string top_text;
        bool found_single = false;
        int single_count = 0;
        int total = 0;

        {
            ContextGuard ctx(api_, sid_);
            if (ctx.valid()) {
                CandidateIterGuard it(api_, sid_);
                while (it.next() && total < rc.window) {
                    const std::string text = it.text();
                    const std::string comment = it.comment();
                    if (total == 0) {
                        top_text = text;
                    }
                    if (CountUtf8Codepoints(text) == 1) {
                        single_count++;
                        if (text == rc.required_single_char) {
                            found_single = true;
                        }
                    }
                    const auto space_pos = comment.find(' ');
                    const std::string lead =
                        space_pos == std::string::npos ? comment : comment.substr(0, space_pos);
                    if (!lead.empty()) {
                        observed_leads.insert(lead);
                    }
                    total++;
                }
            }
        }

        bool leads_ok = !observed_leads.empty();
        for (const auto& lead : observed_leads) {
            if (rc.allowed_leading_syllables.count(lead) == 0) {
                leads_ok = false;
                break;
            }
        }
        const bool top_ok = rc.expected_top_text.empty() || top_text == rc.expected_top_text;

        if (leads_ok && found_single && single_count > 0 && top_ok) {
            std::cout << "[PASS] regression " << rc.label << " (total=" << total
                      << ", single=" << single_count << ", top=" << top_text << ")\n";
            summary_.passed++;
        } else {
            std::cerr << "[FAIL] regression " << rc.label << ": top='" << top_text
                      << "' single_count=" << single_count << " found_required_single("
                      << rc.required_single_char << ")=" << found_single << " observed_leads={";
            for (const auto& lead : observed_leads) {
                std::cerr << lead << " ";
            }
            std::cerr << "}\n";
            summary_.failed++;
        }
    }

    void RunOrder(const OrderCase& oc) {
        if (!MatchesFilters(oc.schema, oc.label, oc.keys)) {
            summary_.skipped++;
            return;
        }
        if (!EnsureSchema(oc.schema)) {
            return;
        }

        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, oc.keys.c_str());

        int before_idx = -1;
        int after_idx = -1;
        {
            CandidateIterGuard it(api_, sid_);
            int idx = 0;
            while (it.next() && idx < oc.window) {
                const std::string text = it.text();
                if (text == oc.expected_before && before_idx == -1) {
                    before_idx = idx;
                }
                if (text == oc.expected_after && after_idx == -1) {
                    after_idx = idx;
                }
                idx++;
            }
        }

        if (before_idx >= 0 && after_idx > before_idx) {
            std::cout << "[PASS] order '" << oc.keys << "': '" << oc.expected_before
                      << "'(idx=" << before_idx << ") > '" << oc.expected_after
                      << "'(idx=" << after_idx << ")\n";
            summary_.passed++;
        } else {
            std::cerr << "[FAIL] order " << oc.label << ": expected '" << oc.expected_before
                      << "' before '" << oc.expected_after << "', got before_idx=" << before_idx
                      << " after_idx=" << after_idx << "\n";
            summary_.failed++;
        }
    }

    void RunTopCoPresent(const TopCoPresentCase& tc) {
        if (!MatchesFilters(tc.schema, tc.label, tc.keys)) {
            summary_.skipped++;
            return;
        }
        if (!EnsureSchema(tc.schema)) {
            return;
        }

        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, tc.keys.c_str());

        std::map<std::string, int> found_indices;
        for (const auto& expected : tc.expected_texts) {
            found_indices[expected] = -1;
        }
        {
            CandidateIterGuard it(api_, sid_);
            int idx = 0;
            while (it.next() && idx < tc.window) {
                const std::string text = it.text();
                const auto entry = found_indices.find(text);
                if (entry != found_indices.end() && entry->second == -1) {
                    entry->second = idx;
                }
                idx++;
            }
        }

        bool ok = true;
        for (const auto& [expected, idx] : found_indices) {
            (void)expected;
            if (idx < 0 || idx > tc.max_rank) {
                ok = false;
                break;
            }
        }

        if (ok) {
            std::cout << "[PASS] top_co_present '" << tc.keys << "':";
            for (const auto& expected : tc.expected_texts) {
                std::cout << " '" << expected << "'(idx=" << found_indices[expected] << ")";
            }
            std::cout << "\n";
            summary_.passed++;
        } else {
            std::cerr << "[FAIL] top_co_present " << tc.label << " (max_rank=" << tc.max_rank
                      << "):";
            for (const auto& expected : tc.expected_texts) {
                std::cerr << " '" << expected << "'(idx=" << found_indices[expected] << ")";
            }
            std::cerr << "\n";
            summary_.failed++;
        }
    }

    void RunUserDictDelete(const UserDictDeleteCase& uc) {
        if (!MatchesFilters(uc.schema, uc.label, uc.keys)) {
            summary_.skipped++;
            return;
        }
        if (!EnsureSchema(uc.schema)) {
            return;
        }

        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, uc.keys.c_str());

        bool selected_all = true;
        for (const auto& step : uc.select_steps) {
            const int idx = FindCandidateIndex(step, uc.window);
            if (idx < 0 || api_->select_candidate(sid_, static_cast<size_t>(idx)) != True) {
                selected_all = false;
                break;
            }
        }

        bool created = false;
        if (selected_all) {
            const CommitGuard commit(api_, sid_);
            created = (commit.text() == uc.expected_commit);
        }

        if (!created) {
            std::cerr << "[FAIL] user_dict_delete " << uc.label << ": failed to create phrase '"
                      << uc.expected_commit << "'\n";
            summary_.failed++;
            return;
        }

        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, uc.retype_keys.c_str());
        const int idx_user = FindCandidateIndex(uc.expected_commit, uc.window);
        if (idx_user < 0) {
            std::cerr << "[FAIL] user_dict_delete " << uc.label << ": created phrase '"
                      << uc.expected_commit << "' not found on retype\n";
            summary_.failed++;
            return;
        }

        const Bool deleted = api_->delete_candidate(sid_, static_cast<size_t>(idx_user));
        const int after_immediate = FindCandidateIndex(uc.expected_commit, uc.window);
        api_->clear_composition(sid_);
        api_->simulate_key_sequence(sid_, uc.retype_keys.c_str());
        const int after_retype = FindCandidateIndex(uc.expected_commit, uc.window);

        if (deleted == True && after_immediate == -1 && after_retype == -1) {
            std::cout << "[PASS] user_dict_delete removed '" << uc.expected_commit
                      << "' (was idx=" << idx_user << ")\n";
            summary_.passed++;
        } else {
            std::cerr << "[FAIL] user_dict_delete " << uc.label << ": deleted=" << deleted
                      << " immediate=" << after_immediate << " retype=" << after_retype << "\n";
            summary_.failed++;
        }
    }

    RimeApi* api_;
    RimeSessionId sid_;
    const RunOptions& options_;
    std::string current_schema_;
    RunSummary summary_;
};

}  // namespace

int CountUtf8Codepoints(const std::string& text) {
    int count = 0;
    for (const char ch : text) {
        const auto byte = static_cast<unsigned char>(ch);
        if ((byte & 0xC0U) != 0x80U) {
            count++;
        }
    }
    return count;
}

RunSummary RunSuite(const CaseSuite& suite, const RunOptions& options) {
    RimeApi* api = rime_get_api();
    if (api == nullptr) {
        throw std::runtime_error("rime_get_api() returned null");
    }

    RimeTraits traits{};
    RIME_STRUCT_INIT(RimeTraits, traits);
    traits.shared_data_dir = options.shared_dir.c_str();
    traits.user_data_dir = options.user_dir.c_str();
    traits.distribution_name = "YaIME-Test";
    traits.distribution_code_name = "yaime-test";
    traits.distribution_version = "0.1.0";
    traits.app_name = "rime.yaime_test";
    traits.min_log_level = 2;  // ERROR only
    traits.log_dir = "";

    api->setup(&traits);
    api->initialize(&traits);
    const RimeGuard rime_guard(api);

    if (api->start_maintenance(options.full_check ? True : False) == True) {
        api->join_maintenance_thread();
    }

    const RimeSessionId sid = api->create_session();
    if (sid == 0) {
        throw std::runtime_error("Failed to create RIME session");
    }
    const SessionGuard session_guard(api, sid);

    Runner runner(api, session_guard.get(), options);
    return runner.Execute(suite);
}

}  // namespace yaime::verify
