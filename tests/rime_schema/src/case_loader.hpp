#ifndef YAIME_RIME_VERIFIER_CASE_LOADER_HPP_
#define YAIME_RIME_VERIFIER_CASE_LOADER_HPP_

#include <string>
#include <vector>

#include "case_types.hpp"

namespace yaime::verify {

// Loads and strictly validates TOML test case files from the given file or
// directory paths (directories are scanned non-recursively for *.toml in
// sorted order). Throws std::runtime_error on invalid paths, parse failures,
// unknown keys, or invalid field values.
CaseSuite LoadCases(const std::vector<std::string>& paths);

}  // namespace yaime::verify

#endif  // YAIME_RIME_VERIFIER_CASE_LOADER_HPP_
