#ifndef YAIME_RIME_VERIFIER_RIME_RUNNER_HPP_
#define YAIME_RIME_VERIFIER_RIME_RUNNER_HPP_

#include <string>

#include "case_types.hpp"

namespace yaime::verify {

struct RunOptions {
    std::string shared_dir;
    std::string user_dir;
    bool full_check = true;
    std::string schema_filter;
    std::string text_filter;
};

struct RunSummary {
    int passed = 0;
    int failed = 0;
    int skipped = 0;
};

int CountUtf8Codepoints(const std::string& text);

// Initializes librime once, executes all matching cases in `suite`, and shuts
// down cleanly via RAII. Throws std::runtime_error if a RIME session cannot be
// created.
RunSummary RunSuite(const CaseSuite& suite, const RunOptions& options);

}  // namespace yaime::verify

#endif  // YAIME_RIME_VERIFIER_RIME_RUNNER_HPP_
