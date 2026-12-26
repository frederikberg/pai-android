#!/usr/bin/env bash
# Adds a Material Symbols Rounded icon (weight 400, 24 dp, Apache 2.0) as a vector drawable.
# Usage: tooling/add-icon.sh <name> [fill]     e.g. tooling/add-icon.sh forum fill -> ic_forum_fill.xml
set -euo pipefail

name=${1:?usage: add-icon.sh <name> [fill]}
variant=${2:-}
[[ -z $variant || $variant == fill ]] || { echo "the second argument is 'fill' or nothing" >&2; exit 2; }

base="https://raw.githubusercontent.com/google/material-design-icons/master/symbols/android/$name/materialsymbolsrounded"
source_file="${name}_${variant:+fill1_}24px.xml"
target="$(dirname "$0")/../app/src/main/res/drawable/ic_${name}${variant:+_fill}.xml"

symbol=$(curl -sfL "$base/$source_file") || { echo "no such symbol: $base/$source_file" >&2; exit 1; }
path=$(sed -n 's/.*android:pathData="\([^"]*\)".*/\1/p' <<<"$symbol")
size=$(sed -n 's/.*android:viewportWidth="\([0-9]*\)".*/\1/p' <<<"$symbol")
[[ -n $path && -n $size ]] || { echo "could not read $source_file" >&2; exit 1; }

cat >"$target" <<XML
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="$size"
    android:viewportHeight="$size">
    <path
        android:fillColor="@android:color/white"
        android:pathData="$path" />
</vector>
XML
echo "$target"
