#include "case_loader.hpp"

#include <algorithm>
#include <cstdint>
#include <filesystem>
#include <limits>
#include <set>
#include <stdexcept>
#include <string>
#include <string_view>
#include <toml++/toml.hpp>
#include <vector>

namespace yaime::verify {
namespace {

namespace fs = std::filesystem;

std::string MakeErrorPrefix(const std::string& file, std::string_view section, size_t index) {
    return file + " [" + std::string(section) + "#" + std::to_string(index) + "]: ";
}

void RejectUnknownKeys(const toml::table& tbl, const std::set<std::string_view>& allowed,
                       const std::string& ctx) {
    for (const auto& [key, val] : tbl) {
        (void)val;
        if (allowed.find(key.str()) == allowed.end()) {
            throw std::runtime_error(ctx + "unknown field '" + std::string(key.str()) + "'");
        }
    }
}

std::string RequireNonEmptyString(const toml::table& tbl, std::string_view key,
                                  const std::string& ctx) {
    const toml::node* node = tbl.get(key);
    const auto* str = node != nullptr ? node->as_string() : nullptr;
    if (str == nullptr) {
        throw std::runtime_error(ctx + "missing or non-string field '" + std::string(key) + "'");
    }
    const std::string value = str->get();
    if (value.empty()) {
        throw std::runtime_error(ctx + "field '" + std::string(key) + "' must not be empty");
    }
    return value;
}

std::string OptionalString(const toml::table& tbl, std::string_view key,
                           const std::string& default_value, const std::string& ctx) {
    const toml::node* node = tbl.get(key);
    if (node == nullptr) {
        return default_value;
    }
    const auto* str = node->as_string();
    if (str == nullptr) {
        throw std::runtime_error(ctx + "field '" + std::string(key) + "' must be a string");
    }
    return str->get();
}

int OptionalInt(const toml::table& tbl, std::string_view key, int default_value, int min_value,
                const std::string& ctx) {
    const toml::node* node = tbl.get(key);
    if (node == nullptr) {
        return default_value;
    }
    const auto* integer = node->as_integer();
    if (integer == nullptr) {
        throw std::runtime_error(ctx + "field '" + std::string(key) + "' must be an integer");
    }
    const int64_t raw = integer->get();
    if (raw < min_value || raw > std::numeric_limits<int>::max()) {
        throw std::runtime_error(ctx + "field '" + std::string(key) + "' out of range (min " +
                                 std::to_string(min_value) + ")");
    }
    return static_cast<int>(raw);
}

bool OptionalBool(const toml::table& tbl, std::string_view key, bool default_value,
                  const std::string& ctx) {
    const toml::node* node = tbl.get(key);
    if (node == nullptr) {
        return default_value;
    }
    const auto* boolean = node->as_boolean();
    if (boolean == nullptr) {
        throw std::runtime_error(ctx + "field '" + std::string(key) + "' must be a boolean");
    }
    return boolean->get();
}

std::vector<std::string> RequireNonEmptyStringArray(const toml::table& tbl, std::string_view key,
                                                    const std::string& ctx) {
    const toml::node* node = tbl.get(key);
    const toml::array* arr = node != nullptr ? node->as_array() : nullptr;
    if (arr == nullptr) {
        throw std::runtime_error(ctx + "missing or non-array field '" + std::string(key) + "'");
    }
    std::vector<std::string> out;
    out.reserve(arr->size());
    for (const auto& elem : *arr) {
        const auto* str = elem.as_string();
        if (str == nullptr) {
            throw std::runtime_error(ctx + "field '" + std::string(key) +
                                     "' must contain only strings");
        }
        const std::string item = str->get();
        if (item.empty()) {
            throw std::runtime_error(ctx + "field '" + std::string(key) +
                                     "' must not contain empty strings");
        }
        out.push_back(item);
    }
    if (out.empty()) {
        throw std::runtime_error(ctx + "field '" + std::string(key) + "' must not be empty");
    }
    return out;
}

const toml::array& RequireTableArray(const toml::table& root, std::string_view section,
                                     const std::string& file) {
    const toml::node* node = root.get(section);
    const toml::array* arr = node != nullptr ? node->as_array() : nullptr;
    if (arr == nullptr) {
        throw std::runtime_error(file + ": top-level key '" + std::string(section) +
                                 "' must be an array of tables");
    }
    if (!arr->is_array_of_tables()) {
        throw std::runtime_error(file + ": top-level key '" + std::string(section) +
                                 "' must contain only tables");
    }
    return *arr;
}

void LoadCandidateCases(const toml::table& root, const std::string& file, CaseSuite& suite) {
    static const std::set<std::string_view> kAllowed = {
        "label",  "schema",   "keys",          "expected_text", "expected_comment_substr",
        "window", "max_rank", "verify_commit", "note",
    };
    const auto& arr = RequireTableArray(root, "candidate", file);
    for (size_t i = 0; i < arr.size(); ++i) {
        const toml::table& tbl = *arr[i].as_table();
        const std::string ctx = MakeErrorPrefix(file, "candidate", i);
        RejectUnknownKeys(tbl, kAllowed, ctx);

        CandidateCase tc;
        tc.source_file = file;
        tc.schema = RequireNonEmptyString(tbl, "schema", ctx);
        tc.keys = RequireNonEmptyString(tbl, "keys", ctx);
        tc.expected_text = RequireNonEmptyString(tbl, "expected_text", ctx);
        tc.expected_comment_substr = OptionalString(tbl, "expected_comment_substr", "", ctx);
        tc.verify_commit = OptionalBool(tbl, "verify_commit", false, ctx);
        tc.label = OptionalString(tbl, "label",
                                  tc.schema + " '" + tc.keys + "' -> " + tc.expected_text, ctx);

        if (tbl.contains("max_rank")) {
            tc.max_rank = OptionalInt(tbl, "max_rank", 0, 0, ctx);
        }
        const bool has_window = tbl.contains("window");
        if (has_window) {
            tc.window = OptionalInt(tbl, "window", 30, 1, ctx);
        } else if (tc.max_rank.has_value()) {
            tc.window = *tc.max_rank + 1;
        } else {
            tc.window = 30;
        }
        if (tc.max_rank.has_value() && tc.window < *tc.max_rank + 1) {
            throw std::runtime_error(ctx + "'window' (" + std::to_string(tc.window) +
                                     ") must be >= max_rank + 1 (" +
                                     std::to_string(*tc.max_rank + 1) + ")");
        }
        suite.candidate_cases.push_back(std::move(tc));
    }
}

void LoadRegressionCases(const toml::table& root, const std::string& file, CaseSuite& suite) {
    static const std::set<std::string_view> kAllowed = {
        "label",
        "schema",
        "keys",
        "trailing_backspaces",
        "allowed_leading_syllables",
        "required_single_char",
        "expected_top_text",
        "window",
        "note",
    };
    const auto& arr = RequireTableArray(root, "regression", file);
    for (size_t i = 0; i < arr.size(); ++i) {
        const toml::table& tbl = *arr[i].as_table();
        const std::string ctx = MakeErrorPrefix(file, "regression", i);
        RejectUnknownKeys(tbl, kAllowed, ctx);

        RegressionCase rc;
        rc.source_file = file;
        rc.schema = RequireNonEmptyString(tbl, "schema", ctx);
        rc.keys = RequireNonEmptyString(tbl, "keys", ctx);
        rc.label = OptionalString(tbl, "label", rc.keys, ctx);
        rc.trailing_backspaces = OptionalInt(tbl, "trailing_backspaces", 0, 0, ctx);
        const auto leads = RequireNonEmptyStringArray(tbl, "allowed_leading_syllables", ctx);
        rc.allowed_leading_syllables.insert(leads.begin(), leads.end());
        rc.required_single_char = RequireNonEmptyString(tbl, "required_single_char", ctx);
        rc.expected_top_text = OptionalString(tbl, "expected_top_text", "", ctx);
        rc.window = OptionalInt(tbl, "window", 150, 1, ctx);
        suite.regression_cases.push_back(std::move(rc));
    }
}

void LoadOrderCases(const toml::table& root, const std::string& file, CaseSuite& suite) {
    static const std::set<std::string_view> kAllowed = {
        "label", "schema", "keys", "expected_before", "expected_after", "window", "note",
    };
    const auto& arr = RequireTableArray(root, "order", file);
    for (size_t i = 0; i < arr.size(); ++i) {
        const toml::table& tbl = *arr[i].as_table();
        const std::string ctx = MakeErrorPrefix(file, "order", i);
        RejectUnknownKeys(tbl, kAllowed, ctx);

        OrderCase oc;
        oc.source_file = file;
        oc.schema = RequireNonEmptyString(tbl, "schema", ctx);
        oc.keys = RequireNonEmptyString(tbl, "keys", ctx);
        oc.expected_before = RequireNonEmptyString(tbl, "expected_before", ctx);
        oc.expected_after = RequireNonEmptyString(tbl, "expected_after", ctx);
        oc.window = OptionalInt(tbl, "window", 60, 2, ctx);
        oc.label = OptionalString(
            tbl, "label",
            oc.schema + " '" + oc.keys + "': " + oc.expected_before + " > " + oc.expected_after,
            ctx);
        suite.order_cases.push_back(std::move(oc));
    }
}

void LoadTopCoPresentCases(const toml::table& root, const std::string& file, CaseSuite& suite) {
    static const std::set<std::string_view> kAllowed = {
        "label", "schema", "keys", "expected_texts", "max_rank", "window", "note",
    };
    const auto& arr = RequireTableArray(root, "top_co_present", file);
    for (size_t i = 0; i < arr.size(); ++i) {
        const toml::table& tbl = *arr[i].as_table();
        const std::string ctx = MakeErrorPrefix(file, "top_co_present", i);
        RejectUnknownKeys(tbl, kAllowed, ctx);

        TopCoPresentCase tc;
        tc.source_file = file;
        tc.schema = RequireNonEmptyString(tbl, "schema", ctx);
        tc.keys = RequireNonEmptyString(tbl, "keys", ctx);
        tc.expected_texts = RequireNonEmptyStringArray(tbl, "expected_texts", ctx);
        tc.max_rank = OptionalInt(tbl, "max_rank", 1, 0, ctx);
        tc.window = OptionalInt(tbl, "window", std::max(10, tc.max_rank + 1), 1, ctx);
        if (tc.window < tc.max_rank + 1) {
            throw std::runtime_error(ctx + "'window' must be >= max_rank + 1");
        }
        tc.label = OptionalString(tbl, "label", tc.schema + " '" + tc.keys + "'", ctx);
        suite.top_co_present_cases.push_back(std::move(tc));
    }
}

void LoadUserDictDeleteCases(const toml::table& root, const std::string& file, CaseSuite& suite) {
    static const std::set<std::string_view> kAllowed = {
        "label",           "schema",      "keys",   "select_steps",
        "expected_commit", "retype_keys", "window", "note",
    };
    const auto& arr = RequireTableArray(root, "user_dict_delete", file);
    for (size_t i = 0; i < arr.size(); ++i) {
        const toml::table& tbl = *arr[i].as_table();
        const std::string ctx = MakeErrorPrefix(file, "user_dict_delete", i);
        RejectUnknownKeys(tbl, kAllowed, ctx);

        UserDictDeleteCase uc;
        uc.source_file = file;
        uc.schema = RequireNonEmptyString(tbl, "schema", ctx);
        uc.keys = RequireNonEmptyString(tbl, "keys", ctx);
        uc.select_steps = RequireNonEmptyStringArray(tbl, "select_steps", ctx);
        uc.expected_commit = RequireNonEmptyString(tbl, "expected_commit", ctx);
        uc.retype_keys = OptionalString(tbl, "retype_keys", uc.keys, ctx);
        if (uc.retype_keys.empty()) {
            throw std::runtime_error(ctx + "field 'retype_keys' must not be empty");
        }
        uc.window = OptionalInt(tbl, "window", 150, 1, ctx);
        uc.label = OptionalString(tbl, "label", uc.schema + " '" + uc.expected_commit + "'", ctx);
        suite.user_dict_delete_cases.push_back(std::move(uc));
    }
}

void LoadSingleFile(const fs::path& file_path, CaseSuite& suite) {
    static const std::set<std::string_view> kTopAllowed = {
        "candidate", "regression", "order", "top_co_present", "user_dict_delete",
    };
    const std::string file_str = file_path.string();
    toml::table root;
    try {
        root = toml::parse_file(file_str);
    } catch (const toml::parse_error& err) {
        throw std::runtime_error(file_str +
                                 ": TOML parse error: " + std::string(err.description()));
    }

    for (const auto& [key, val] : root) {
        (void)val;
        const std::string_view section = key.str();
        if (kTopAllowed.find(section) == kTopAllowed.end()) {
            throw std::runtime_error(file_str + ": unknown top-level table '" +
                                     std::string(section) + "'");
        }
    }

    if (root.contains("candidate")) {
        LoadCandidateCases(root, file_str, suite);
    }
    if (root.contains("regression")) {
        LoadRegressionCases(root, file_str, suite);
    }
    if (root.contains("order")) {
        LoadOrderCases(root, file_str, suite);
    }
    if (root.contains("top_co_present")) {
        LoadTopCoPresentCases(root, file_str, suite);
    }
    if (root.contains("user_dict_delete")) {
        LoadUserDictDeleteCases(root, file_str, suite);
    }
}

std::vector<fs::path> ExpandPaths(const std::vector<std::string>& raw_paths) {
    std::vector<fs::path> files;
    for (const std::string& raw : raw_paths) {
        const fs::path p(raw);
        if (!fs::exists(p)) {
            throw std::runtime_error("Case path does not exist: " + raw);
        }
        if (fs::is_directory(p)) {
            std::vector<fs::path> dir_files;
            for (const auto& entry : fs::directory_iterator(p)) {
                if (entry.is_regular_file() && entry.path().extension() == ".toml") {
                    dir_files.push_back(entry.path());
                }
            }
            std::sort(dir_files.begin(), dir_files.end());
            files.insert(files.end(), dir_files.begin(), dir_files.end());
        } else if (fs::is_regular_file(p)) {
            files.push_back(p);
        } else {
            throw std::runtime_error("Case path is neither a regular file nor a directory: " + raw);
        }
    }
    if (files.empty()) {
        throw std::runtime_error("No TOML case files found in provided --cases paths");
    }
    return files;
}

}  // namespace

CaseSuite LoadCases(const std::vector<std::string>& paths) {
    const std::vector<fs::path> files = ExpandPaths(paths);
    CaseSuite suite;
    for (const auto& file_path : files) {
        LoadSingleFile(file_path, suite);
    }
    if (suite.total_count() == 0) {
        throw std::runtime_error("Loaded TOML files contained zero test cases");
    }
    return suite;
}

}  // namespace yaime::verify
