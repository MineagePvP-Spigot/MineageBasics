#!/bin/bash
set -eu
here="$(cd "$(dirname "$0")" && pwd)"
jar="${1:?Supply the MineageBasics JAR}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp="$jar:${PAPER:?Set PAPER to a PaperSpigot 445 1.8.8 jar}"
javac -encoding UTF-8 -cp "$cp" -d "$tmp" "$here/BasicsRegression.java"
java -cp "$tmp:$cp" org.originmc.fbasics.BasicsRegression "${2:-211}"
if [ -f "$here/../libs/Factions-2.7.jar" ] && [ -f "$here/../libs/MassiveCore-2.7.jar" ]; then
    cp="$cp:$here/../libs/Factions-2.7.jar:$here/../libs/MassiveCore-2.7.jar"
    javac -encoding UTF-8 -cp "$cp" -d "$tmp" "$here/Locales.java"
    java -cp "$tmp:$cp" Locales
else
    echo "Skipped the optional Factions 2.7 locale test. Run prepare-dependencies.sh first."
fi
