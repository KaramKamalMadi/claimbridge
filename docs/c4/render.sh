#!/usr/bin/env bash
# Regenerates the C4 diagram images from workspace.dsl (needs Docker).
set -euo pipefail
cd "$(dirname "$0")"
run() { docker run --rm -u "$(id -u):$(id -g)" -v "$PWD":/work -w /work "$@"; }
rm -rf plantuml images
run structurizr/structurizr export -workspace workspace.dsl -format plantuml/c4plantuml -output plantuml
run plantuml/plantuml -tsvg -o ../images plantuml/*.puml
run plantuml/plantuml -tpng -o ../images plantuml/*.puml
rm -rf plantuml
