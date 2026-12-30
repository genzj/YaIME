#ifndef YAIME_RIME_VERIFIER_CASE_TYPES_HPP_
#define YAIME_RIME_VERIFIER_CASE_TYPES_HPP_

#include <optional>
#include <set>
#include <string>
#include <vector>

namespace yaime::verify {

struct CandidateCase {
    std::string source_file;
    std::string label;
    std::string schema;
    std::string keys;
    std::string expected_text;
    std::string expected_comment_substr;
    int window = 30;
    std::optional<int> max_rank;
    bool verify_commit = false;
};

struct RegressionCase {
    std::string source_file;
    std::string label;
    std::string schema;
    std::string keys;
    int trailing_backspaces = 0;
    std::set<std::string> allowed_leading_syllables;
    std::string required_single_char;
    std::string expected_top_text;
    int window = 150;
};

struct OrderCase {
    std::string source_file;
    std::string label;
    std::string schema;
    std::string keys;
    std::string expected_before;
    std::string expected_after;
    int window = 60;
};

struct TopCoPresentCase {
    std::string source_file;
    std::string label;
    std::string schema;
    std::string keys;
    std::vector<std::string> expected_texts;
    int max_rank = 1;
    int window = 10;
};

struct UserDictDeleteCase {
    std::string source_file;
    std::string label;
    std::string schema;
    std::string keys;
    std::vector<std::string> select_steps;
    std::string expected_commit;
    std::string retype_keys;
    int window = 150;
};

struct CaseSuite {
    std::vector<CandidateCase> candidate_cases;
    std::vector<RegressionCase> regression_cases;
    std::vector<OrderCase> order_cases;
    std::vector<TopCoPresentCase> top_co_present_cases;
    std::vector<UserDictDeleteCase> user_dict_delete_cases;

    [[nodiscard]] size_t total_count() const {
        return candidate_cases.size() + regression_cases.size() + order_cases.size() +
               top_co_present_cases.size() + user_dict_delete_cases.size();
    }
};

}  // namespace yaime::verify

#endif  // YAIME_RIME_VERIFIER_CASE_TYPES_HPP_
