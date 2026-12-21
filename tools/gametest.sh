#!/bin/sh
# Runs the in-game tests on a throwaway copy of a modded server.
# Usage: tools/gametest.sh <server folder> <test folder> [datapack folder]   (the datapack's camp levels replace the mod's)
# Build first: ./gradlew build gametestJar
set -e
SERVER="$1"; RUN="$2"; ROOT="$(cd "$(dirname "$0")/.." && pwd)"
test -d "$SERVER/libraries" || { echo "No NeoForge server in $SERVER"; exit 2; }
mkdir -p "$RUN/mods"
# Hard links: no extra disk space, and the server's own folder is never written to.
test -d "$RUN/libraries" || cp -rl "$SERVER/libraries" "$RUN/libraries"
for jar in Cobblemon-neoforge kotlinforforge cobbleworkers ftb-teams ftb-library architectury rctmod rctapi; do
  ls "$RUN/mods/$jar"* >/dev/null 2>&1 || cp -l "$SERVER/mods/$jar"*.jar "$RUN/mods/"
done
rm -f "$RUN/mods/Cobblestead"*.jar
cp "$ROOT"/build/libs/Cobblestead-[0-9]*.jar "$ROOT"/build/libs/Cobblestead-gametest-*.jar "$RUN/mods/"
if [ -n "$3" ]; then (cd "$3" && jar uf "$(cygpath -w "$(ls "$RUN"/mods/Cobblestead-gametest-*.jar)")" data/cobblestead); fi
echo "eula=true" > "$RUN/eula.txt"
cd "$RUN"
ARGS=$(ls libraries/net/neoforged/neoforge/*/win_args.txt | tail -1)
"${JAVA:-java}" -Xmx2G -Dneoforge.enableGameTest=true -Dneoforge.gameTestServer=true \
  -Dneoforge.enabledGameTestNamespaces=cobblestead_gametest "@$ARGS" nogui > gametest.log 2>&1 || true
# The server exits with 0 even when nothing ran, so only its verdict counts.
grep -E "required tests|failed|No test functions" gametest.log || true
grep -qE "All [0-9]+ required tests passed" gametest.log
