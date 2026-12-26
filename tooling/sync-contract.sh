#!/usr/bin/env bash
# Vendor the declarations of the server's TypeScript API types that the contract models mirror, the
# list of routes a guest may call, and the vocabulary of signs the app's one table is held to.
#
# The only writer of contract/src/test/resources/api-contract/{types.ts,guest-routes.txt,signs.json,SYNCED_AT};
# never edit those by hand. interfaces/<area>.txt (same directory) name the interfaces and type aliases
# to keep, one per line and one file per area of the app; ContractTest holds each file equal to the
# models and enums its area registers. Comments are dropped, so the snapshot is the field and literal
# names alone. SYNCED_AT records the commit it was taken from.
#
# Needs read access to the backend repository: a logged-in gh, or GH_TOKEN in the environment.
#
# Usage: tooling/sync-contract.sh <backend-sha>

set -euo pipefail

if [ $# -ne 1 ]; then
    echo "usage: $0 <backend-sha>" >&2
    exit 1
fi

sha="$1"
# SYNCED_AT must name the exact commit; ContractTest compares it as a full sha.
if ! [[ "$sha" =~ ^[0-9a-f]{40}$ ]]; then
    echo "need the full 40-character commit sha, got '$sha' (git rev-parse <ref> in pai-cloud)" >&2
    exit 1
fi
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
dest="$root/contract/src/test/resources/api-contract"
names_dir="$dest/interfaces"
repo="frederikberg/pai-cloud"
path="web/src/api/types.ts"
auth_path="backend/src/pai_cloud/auth.py"
signs_path="shared/signs.json"

source_file="$(mktemp)"
names="$(mktemp)"
trap 'rm -f "$source_file" "$names"' EXIT
cat "$names_dir"/*.txt > "$names"

echo "fetching $path @ $sha"
gh api "repos/$repo/contents/$path?ref=$sha" -H "Accept: application/vnd.github.raw" > "$source_file"

# Keeps each wanted declaration whole: an interface runs to the closing brace in column 0, a type
# alias to the line that ends in a semicolon. Whole-line comments and trailing ones go.
awk -v names_file="$names" '
    BEGIN {
        while ((getline line < names_file) > 0) if (line != "") wanted[line] = 1
        close(names_file)
    }
    function clean(text) {
        sub(/[ \t]*\/\/.*$/, "", text)
        gsub(/\/\*[^*]*\*\//, "", text)
        return text
    }
    skipping_comment {
        if ($0 ~ /\*\//) skipping_comment = 0
        next
    }
    /^[ \t]*\/\*/ {
        if ($0 !~ /\*\//) skipping_comment = 1
        next
    }
    /^[ \t]*(\/\/|\*)/ { next }
    !in_decl && /^export (interface|type) / {
        name = $3
        sub(/[^A-Za-z0-9_].*$/, "", name)
        if (!(name in wanted)) next
        in_decl = 1
        kind = $2
        seen[name] = 1
    }
    in_decl {
        line = clean($0)
        if (line ~ /^[ \t]*$/) next
        print line
        if ((kind == "interface" && line ~ /^}/) || (kind == "type" && line ~ /;[ \t]*$/)) {
            in_decl = 0
            print ""
        }
        next
    }
    END {
        for (n in wanted) if (!(n in seen)) { print "missing declaration: " n > "/dev/stderr"; failed = 1 }
        if (failed) exit 1
    }
' "$source_file" > "$dest/types.ts.new"

# The guest route table: every `("METHOD", "/api/...")` entry of GUEST_REACHABLE a signed-in caller
# reaches (entries gated NO_LOGIN carry a credential of their own and are left out), one
# `METHOD /path` per line, then one `PREFIX /path` line per GUEST_REACHABLE_PREFIXES entry, whose every
# route a guest reaches whatever its method. An entry may span lines.
echo "fetching $auth_path @ $sha"
gh api "repos/$repo/contents/$auth_path?ref=$sha" -H "Accept: application/vnd.github.raw" > "$source_file"
awk '
    /^GUEST_REACHABLE: / { in_table = 1; next }
    /^GUEST_REACHABLE_PREFIXES: / { in_prefixes = 1; next }
    (in_table || in_prefixes) && /^[)}]/ { in_table = 0; in_prefixes = 0; next }
    in_table {
        line = $0
        sub(/#.*$/, "", line)
        entry = entry line
        if (entry !~ /\)[ \t]*:[ \t]*[^ \t]/) next
        if (match(entry, /"[A-Z]+",[ \t]*"[^"]+"/)) {
            pair = substr(entry, RSTART, RLENGTH)
            gsub(/"/, "", pair)
            split(pair, parts, /,[ \t]*/)
            if (parts[2] ~ /^\/api\// && entry !~ /:[ \t]*NO_LOGIN/) print "ROUTE " parts[1] " " parts[2]
        }
        entry = ""
        next
    }
    in_prefixes {
        line = $0
        while (match(line, /"\/[^"]*"/)) {
            print "PREFIX " substr(line, RSTART + 1, RLENGTH - 2)
            line = substr(line, RSTART + RLENGTH)
        }
    }
' "$source_file" > "$source_file.routes"
{
    grep '^ROUTE ' "$source_file.routes" | sed 's/^ROUTE //' | sort
    grep '^PREFIX ' "$source_file.routes" | sort
} > "$dest/guest-routes.txt.new"
rm -f "$source_file.routes"
if ! grep -q '^GET /api/' "$dest/guest-routes.txt.new" || ! grep -q '^PREFIX ' "$dest/guest-routes.txt.new"; then
    echo "no guest routes found in $auth_path" >&2
    exit 1
fi

echo "fetching $signs_path @ $sha"
gh api "repos/$repo/contents/$signs_path?ref=$sha" -H "Accept: application/vnd.github.raw" > "$dest/signs.json.new"

mv "$dest/signs.json.new" "$dest/signs.json"
mv "$dest/types.ts.new" "$dest/types.ts"
mv "$dest/guest-routes.txt.new" "$dest/guest-routes.txt"
echo "$sha" > "$dest/SYNCED_AT"
echo "vendored $dest against $sha"
