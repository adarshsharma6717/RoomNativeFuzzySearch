cmake_minimum_required(VERSION 3.22.1)

# Builds libLavenshtein.so — the runtime-loadable SQLite C extension registered with Room.
project("Lavenshtein" LANGUAGES C)

add_library(Lavenshtein SHARED levenshtein.c)

# Aggressive optimization (-O3) keeps per-row edit-distance evaluation fast across 111k+ entries.
target_compile_options(Lavenshtein PRIVATE -O3 -Wall -Wextra)

# Required 16 KB ELF segment alignment for Android 15+ (API 35+) devices.
target_link_options(Lavenshtein PRIVATE "-Wl,-z,max-page-size=16384")
