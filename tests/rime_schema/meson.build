project(
  'yaime-rime-verifier',
  'cpp',
  version: '0.1.0',
  meson_version: '>=1.1.0',
  default_options: [
    'cpp_std=c++17',
    'warning_level=3',
    'werror=true',
    'optimization=2',
  ],
)

rime_dep = dependency('rime')
toml_dep = dependency('tomlplusplus')
python3 = find_program('python3')

cpp = meson.get_compiler('cpp')
extra_args = cpp.get_supported_arguments([
  '-Wshadow',
  '-Wformat=2',
  '-Wnull-dereference',
])

verifier = executable(
  'yaime_rime_verifier',
  files(
    'src/main.cpp',
    'src/case_loader.cpp',
    'src/rime_runner.cpp',
  ),
  include_directories: include_directories('src'),
  dependencies: [rime_dep, toml_dep],
  cpp_args: extra_args,
)

executable(
  'yaime_rime_bench',
  files('src/bench_main.cpp'),
  include_directories: include_directories('src'),
  dependencies: [rime_dep],
  cpp_args: extra_args,
)

repo_root = meson.current_source_dir() / '..' / '..'
verify_script = repo_root / 'scripts' / 'verify_rime_schemas.py'
test(
  'rime-schema-verify',
  python3,
  args: [
    verify_script,
    '--no-build',
    '--verifier-bin',
    verifier.full_path(),
  ],
  depends: [verifier],
  timeout: 120,
)
