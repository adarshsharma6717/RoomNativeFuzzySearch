/*
 * Loadable SQLite C extension exposing `levenshtein(string1, string2)`.
 *
 * Loaded at runtime via `BundledSQLiteDriver.addExtension("libLavenshtein.so", "sqlite3_extension_init")`
 * so Room `@RawQuery` statements can filter and rank words by edit distance directly inside SQLite.
 */
#include "sqlite3ext.h"
SQLITE_EXTENSION_INIT1

#include <ctype.h>
#include <stdlib.h>
#include <string.h>

static int min3(int a, int b, int c) {
    int m = a < b ? a : b;
    return m < c ? m : c;
}

/**
 * Computes case-insensitive ASCII Levenshtein edit distance in O(min(N, M)) memory.
 * Uses a stack buffer for typical dictionary words (<= 128 chars) to avoid heap allocations
 * while scanning thousands of SQLite rows, falling back to `malloc` only for long inputs.
 */
static int calculateLevenshtein(const char *str1, const char *str2) {
    int len1 = (int)strlen(str1);
    int len2 = (int)strlen(str2);
    if (len1 == 0) return len2;
    if (len2 == 0) return len1;

    /* Ensure str2 is the shorter string so the DP row uses minimal memory. */
    if (len1 < len2) {
        const char *tmpStr = str1;
        str1 = str2;
        str2 = tmpStr;
        int tmpLen = len1;
        len1 = len2;
        len2 = tmpLen;
    }

    int stackRow[129];
    int *row = (len2 + 1 <= 129)
        ? stackRow
        : (int *)malloc((size_t)(len2 + 1) * sizeof(int));
    if (!row) return -1;

    for (int j = 0; j <= len2; j++) {
        row[j] = j;
    }

    for (int i = 1; i <= len1; i++) {
        int prevDiag = row[0];
        row[0] = i;
        unsigned char c1 = (unsigned char)tolower((unsigned char)str1[i - 1]);
        for (int j = 1; j <= len2; j++) {
            int temp = row[j];
            unsigned char c2 = (unsigned char)tolower((unsigned char)str2[j - 1]);
            int cost = (c1 == c2) ? 0 : 1;
            row[j] = min3(row[j] + 1, row[j - 1] + 1, prevDiag + cost);
            prevDiag = temp;
        }
    }

    int distance = row[len2];
    if (row != stackRow) free(row);
    return distance;
}

/**
 * SQLite scalar callback: `levenshtein(string1, string2) -> INTEGER`.
 * Returns NULL if either argument is SQL NULL.
 */
static void levenshtein(sqlite3_context *context, int argc, sqlite3_value **argv) {
    if (argc != 2) {
        sqlite3_result_error(context, "Usage: levenshtein(string1, string2)", -1);
        return;
    }
    if (sqlite3_value_type(argv[0]) == SQLITE_NULL || sqlite3_value_type(argv[1]) == SQLITE_NULL) {
        sqlite3_result_null(context);
        return;
    }

    const char *str1 = (const char *)sqlite3_value_text(argv[0]);
    const char *str2 = (const char *)sqlite3_value_text(argv[1]);
    if (str1 == NULL || str2 == NULL) {
        sqlite3_result_null(context);
        return;
    }

    int result = calculateLevenshtein(str1, str2);
    if (result < 0) {
        sqlite3_result_error_nomem(context);
        return;
    }
    sqlite3_result_int(context, result);
}

/**
 * Entry point invoked by SQLite's `sqlite3_load_extension`.
 * Registers `levenshtein` as `SQLITE_DETERMINISTIC` so SQLite can optimize repeated calls.
 */
__attribute__((visibility("default")))
int sqlite3_extension_init(sqlite3 *db, char **pzErrMsg, const sqlite3_api_routines *pApi) {
    (void)pzErrMsg;
    int rc = SQLITE_OK;
    SQLITE_EXTENSION_INIT2(pApi);

    rc = sqlite3_create_function(
        db, "levenshtein", 2, SQLITE_UTF8 | SQLITE_DETERMINISTIC, 0, levenshtein, 0, 0
    );

    return rc;
}
