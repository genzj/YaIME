#include <exception>
#include <iostream>
#include <string>
#include <string_view>
#include <vector>

#include "case_loader.hpp"
#include "rime_runner.hpp"

namespace {

void PrintUsage(std::string_view prog) {
    std::cerr << "Usage: " << prog
              << " --shared-dir <dir> --user-dir <dir> --cases <path> [--cases <path> ...]\n"
              << "       [--no-full-check] [--schema <id>] [--filter <substr>]\n";
}

bool RequireArgValue(const std::vector<std::string_view>& args, size_t& index,
                     std::string_view flag, std::string& out) {
    if (index + 1 >= args.size()) {
        std::cerr << "Missing value for " << flag << "\n";
        return false;
    }
    out = std::string(args[++index]);
    return true;
}

}  // namespace

int main(int argc, char** argv) {
    std::vector<std::string_view> args;
    args.reserve(static_cast<size_t>(argc > 0 ? argc : 0));
    for (int i = 0; i < argc; ++i) {
        args.emplace_back(argv[i]);  // NOLINT(cppcoreguidelines-pro-bounds-pointer-arithmetic)
    }
    const std::string_view prog = args.empty() ? std::string_view("yaime_rime_verifier") : args[0];

    yaime::verify::RunOptions options;
    std::vector<std::string> case_paths;

    for (size_t i = 1; i < args.size(); ++i) {
        const std::string_view arg = args[i];
        if (arg == "--help" || arg == "-h") {
            PrintUsage(prog);
            return 0;
        }
        if (arg == "--shared-dir") {
            if (!RequireArgValue(args, i, arg, options.shared_dir)) {
                return 2;
            }
        } else if (arg == "--user-dir") {
            if (!RequireArgValue(args, i, arg, options.user_dir)) {
                return 2;
            }
        } else if (arg == "--cases") {
            std::string path;
            if (!RequireArgValue(args, i, arg, path)) {
                return 2;
            }
            case_paths.push_back(std::move(path));
        } else if (arg == "--no-full-check") {
            options.full_check = false;
        } else if (arg == "--schema") {
            if (!RequireArgValue(args, i, arg, options.schema_filter)) {
                return 2;
            }
        } else if (arg == "--filter") {
            if (!RequireArgValue(args, i, arg, options.text_filter)) {
                return 2;
            }
        } else {
            std::cerr << "Unknown argument: " << arg << "\n";
            PrintUsage(prog);
            return 2;
        }
    }

    if (options.shared_dir.empty() || options.user_dir.empty() || case_paths.empty()) {
        std::cerr << "Error: --shared-dir, --user-dir, and at least one --cases path are "
                     "required.\n";
        PrintUsage(prog);
        return 2;
    }

    yaime::verify::CaseSuite suite;
    try {
        suite = yaime::verify::LoadCases(case_paths);
    } catch (const std::exception& err) {
        std::cerr << "Case validation error: " << err.what() << "\n";
        return 2;
    }

    try {
        const auto summary = yaime::verify::RunSuite(suite, options);
        std::cout << "Summary: " << summary.passed << " passed, " << summary.failed << " failed, "
                  << summary.skipped << " skipped.\n";
        if (summary.passed == 0 && summary.failed == 0) {
            std::cerr << "Error: filters matched zero test cases.\n";
            return 2;
        }
        return summary.failed == 0 ? 0 : 1;
    } catch (const std::exception& err) {
        std::cerr << "Runtime error: " << err.what() << "\n";
        return 1;
    }
}
