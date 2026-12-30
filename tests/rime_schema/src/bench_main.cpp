#include <rime_api.h>

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <exception>
#include <fstream>
#include <iomanip>
#include <iostream>
#include <map>
#include <numeric>
#include <sstream>
#include <stdexcept>
#include <string>
#include <string_view>
#include <vector>

namespace {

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

   private:
    RimeApi* api_;
    RimeContext ctx_{};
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
    [[nodiscard]] bool next() { return active_ && (api_->candidate_list_next(&iter_) == True); }

   private:
    RimeApi* api_;
    RimeCandidateListIterator iter_{};
    bool active_ = false;
};

struct SequenceSpec {
    std::string category;
    std::string keys;
};

struct BenchOptions {
    std::string shared_dir;
    std::string user_dir;
    std::string schema_id;
    std::string sequences_file;
    int warmup = 3;
    int iters = 15;
    int candidate_window = 20;
};

struct LatencyStats {
    size_t count = 0;
    double mean_us = 0.0;
    double p50_us = 0.0;
    double p95_us = 0.0;
    double p99_us = 0.0;
    double max_us = 0.0;
};

bool RequireArgValue(const std::vector<std::string_view>& args, size_t& index,
                     std::string_view flag, std::string& out) {
    if (index + 1 >= args.size()) {
        std::cerr << "Missing value for " << flag << "\n";
        return false;
    }
    out = std::string(args[++index]);
    return true;
}

int ParsePositiveInt(const std::string& raw, std::string_view flag) {
    const int val = std::stoi(raw);
    if (val <= 0) {
        throw std::invalid_argument("Expected positive integer for " + std::string(flag));
    }
    return val;
}

int64_t ReadVmRssKb() {
    std::ifstream status("/proc/self/status");
    std::string line;
    while (std::getline(status, line)) {
        if (line.rfind("VmRSS:", 0) == 0) {
            std::istringstream iss(line.substr(6));
            int64_t kb = 0;
            iss >> kb;
            return kb;
        }
    }
    return 0;
}

std::vector<SequenceSpec> LoadSequences(const std::string& path) {
    std::ifstream in(path);
    if (!in.is_open()) {
        throw std::runtime_error("Failed to open sequences file: " + path);
    }
    std::vector<SequenceSpec> out;
    std::string line;
    while (std::getline(in, line)) {
        if (line.empty() || line[0] == '#') {
            continue;
        }
        const size_t tab = line.find('\t');
        if (tab == std::string::npos || tab == 0 || tab + 1 >= line.size()) {
            throw std::runtime_error("Invalid sequence line (expected category<TAB>keys): " + line);
        }
        out.push_back(SequenceSpec{line.substr(0, tab), line.substr(tab + 1)});
    }
    if (out.empty()) {
        throw std::runtime_error("No benchmark sequences found in " + path);
    }
    return out;
}

double Percentile(const std::vector<double>& sorted, double pct) {
    if (sorted.empty()) {
        return 0.0;
    }
    const double rank = (pct / 100.0) * static_cast<double>(sorted.size() - 1);
    const auto idx = static_cast<size_t>(std::lround(rank));
    return sorted[std::min(idx, sorted.size() - 1)];
}

LatencyStats ComputeStats(std::vector<double> samples) {
    LatencyStats stats{};
    if (samples.empty()) {
        return stats;
    }
    std::sort(samples.begin(), samples.end());
    const double sum = std::accumulate(samples.begin(), samples.end(), 0.0);
    stats.count = samples.size();
    stats.mean_us = sum / static_cast<double>(samples.size());
    stats.p50_us = Percentile(samples, 50.0);
    stats.p95_us = Percentile(samples, 95.0);
    stats.p99_us = Percentile(samples, 99.0);
    stats.max_us = samples.back();
    return stats;
}

void TypeAndMaterialize(RimeApi* api, RimeSessionId sid, const std::string& keys, int window,
                        std::vector<double>* key_samples_us) {
    api->clear_composition(sid);
    for (const char ch : keys) {
        const auto start = std::chrono::steady_clock::now();
        api->process_key(sid, static_cast<unsigned char>(ch), 0);
        {
            const ContextGuard ctx(api, sid);
            CandidateIterGuard iter(api, sid);
            int fetched = 0;
            while (fetched < window && iter.next()) {
                ++fetched;
            }
        }
        const auto end = std::chrono::steady_clock::now();
        if (key_samples_us != nullptr) {
            const double elapsed_us =
                std::chrono::duration<double, std::micro>(end - start).count();
            key_samples_us->push_back(elapsed_us);
        }
    }
    api->clear_composition(sid);
}

void PrintStatsJson(const LatencyStats& st) {
    std::cout << std::fixed << std::setprecision(2) << "{\"count\":" << st.count
              << ",\"mean_us\":" << st.mean_us << ",\"p50_us\":" << st.p50_us
              << ",\"p95_us\":" << st.p95_us << ",\"p99_us\":" << st.p99_us
              << ",\"max_us\":" << st.max_us << "}";
}

int RunBenchmark(const BenchOptions& opts) {
    const auto sequences = LoadSequences(opts.sequences_file);

    RimeApi* api = rime_get_api();
    if (api == nullptr) {
        throw std::runtime_error("rime_get_api() returned null");
    }

    RimeTraits traits{};
    RIME_STRUCT_INIT(RimeTraits, traits);
    traits.shared_data_dir = opts.shared_dir.c_str();
    traits.user_data_dir = opts.user_dir.c_str();
    traits.distribution_name = "YaIME-Bench";
    traits.distribution_code_name = "yaime-bench";
    traits.distribution_version = "0.1.0";
    traits.app_name = "rime.yaime_bench";
    traits.min_log_level = 2;
    traits.log_dir = "";

    api->setup(&traits);
    api->initialize(&traits);
    const RimeGuard rime_guard(api);

    const int64_t rss_before_kb = ReadVmRssKb();
    const RimeSessionId sid = api->create_session();
    if (sid == 0) {
        throw std::runtime_error("Failed to create RIME session");
    }
    const SessionGuard session_guard(api, sid);

    if (api->select_schema(sid, opts.schema_id.c_str()) != True) {
        throw std::runtime_error("Failed to select schema: " + opts.schema_id);
    }

    for (int w = 0; w < opts.warmup; ++w) {
        for (const auto& seq : sequences) {
            TypeAndMaterialize(api, sid, seq.keys, opts.candidate_window, nullptr);
        }
    }
    const int64_t rss_after_kb = ReadVmRssKb();

    std::vector<double> all_key_us;
    std::map<std::string, std::vector<double>> by_category_us;

    for (int iter = 0; iter < opts.iters; ++iter) {
        for (const auto& seq : sequences) {
            std::vector<double> local_us;
            local_us.reserve(seq.keys.size());
            TypeAndMaterialize(api, sid, seq.keys, opts.candidate_window, &local_us);
            all_key_us.insert(all_key_us.end(), local_us.begin(), local_us.end());
            auto& cat_vec = by_category_us[seq.category];
            cat_vec.insert(cat_vec.end(), local_us.begin(), local_us.end());
        }
    }

    const LatencyStats overall = ComputeStats(std::move(all_key_us));

    std::cout << "{\"schema\":\"" << opts.schema_id << "\",\"rss_before_kb\":" << rss_before_kb
              << ",\"rss_after_kb\":" << rss_after_kb << ",\"overall\":";
    PrintStatsJson(overall);
    std::cout << ",\"categories\":{";
    bool first = true;
    for (auto& entry : by_category_us) {
        if (!first) {
            std::cout << ",";
        }
        first = false;
        std::cout << "\"" << entry.first << "\":";
        PrintStatsJson(ComputeStats(std::move(entry.second)));
    }
    std::cout << "}}\n";
    return 0;
}

}  // namespace

int main(int argc, char** argv) {
    std::vector<std::string_view> args;
    args.reserve(static_cast<size_t>(argc > 0 ? argc : 0));
    for (int i = 0; i < argc; ++i) {
        args.emplace_back(argv[i]);  // NOLINT(cppcoreguidelines-pro-bounds-pointer-arithmetic)
    }

    BenchOptions opts;
    try {
        for (size_t i = 1; i < args.size(); ++i) {
            const std::string_view arg = args[i];
            std::string val;
            if (arg == "--shared-dir") {
                if (!RequireArgValue(args, i, arg, opts.shared_dir)) {
                    return 2;
                }
            } else if (arg == "--user-dir") {
                if (!RequireArgValue(args, i, arg, opts.user_dir)) {
                    return 2;
                }
            } else if (arg == "--schema") {
                if (!RequireArgValue(args, i, arg, opts.schema_id)) {
                    return 2;
                }
            } else if (arg == "--sequences-file") {
                if (!RequireArgValue(args, i, arg, opts.sequences_file)) {
                    return 2;
                }
            } else if (arg == "--warmup") {
                if (!RequireArgValue(args, i, arg, val)) {
                    return 2;
                }
                opts.warmup = ParsePositiveInt(val, arg);
            } else if (arg == "--iters") {
                if (!RequireArgValue(args, i, arg, val)) {
                    return 2;
                }
                opts.iters = ParsePositiveInt(val, arg);
            } else if (arg == "--window") {
                if (!RequireArgValue(args, i, arg, val)) {
                    return 2;
                }
                opts.candidate_window = ParsePositiveInt(val, arg);
            } else {
                std::cerr << "Unknown argument: " << arg << "\n";
                return 2;
            }
        }
        if (opts.shared_dir.empty() || opts.user_dir.empty() || opts.schema_id.empty() ||
            opts.sequences_file.empty()) {
            std::cerr << "Usage: yaime_rime_bench --shared-dir <dir> --user-dir <dir> "
                         "--schema <id> --sequences-file <path> [--warmup N] [--iters N] "
                         "[--window N]\n";
            return 2;
        }
        return RunBenchmark(opts);
    } catch (const std::exception& err) {
        std::cerr << "Benchmark error: " << err.what() << "\n";
        return 1;
    }
}
