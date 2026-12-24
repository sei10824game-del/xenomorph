#!/bin/bash
# Repaints the creature skins after a change to the geometry (XenoModel, SmallModels, Sculpt) or to paint.py.
#   tools/bake/bake.sh all | small | <caste id> ...        needs JDK 17, python3 with numpy + pillow; about 10 s per caste on 4 cores
#   PAINT_ONLY=1 tools/bake/bake.sh <caste id> ...         reuse the geometry buffers of the last bake
set -e; cd "$(dirname "$0")/../.."; G=build/bake; T=src/main/resources/assets/xenomorph/textures/entity; mkdir -p $G/cls
if [ -z "$PAINT_ONLY" ]; then
  ./gradlew -q classes; CP="build/classes/java/main:$(./gradlew -q -I tools/bake/cp.gradle printCp | tail -1)"
  javac -nowarn -cp "$CP" -d $G/cls tools/dev/SmallSculpts.java tools/dev/Bake.java; java -cp "$G/cls:$CP" Bake $G 512 "$@"
fi
python3 -I tools/bake/overlays.py $T
if [ "$1" = all ]; then python3 tools/bake/paint.py $G $T; elif [ "$1" = small ]; then python3 tools/bake/paint.py $G $T facehugger chestburster egg; else python3 tools/bake/paint.py $G $T "$@"; fi
