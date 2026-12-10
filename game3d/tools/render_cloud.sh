#!/bin/bash
# Pictures of game3d on a Linux machine without a GPU or a screen (cloud sessions, CI): the game draws into a virtual
# X screen (Xvfb) through Mesa's software Vulkan (lavapipe), with the same Forward+ renderer as on the Mac.
#   game3d/tools/render_cloud.sh --views=/tmp/v [--only=harbour]     godot user args: the render flags (game3d/README.md)
#   game3d/tools/render_cloud.sh make sheet-check ROLE=captain       any command, run under the virtual screen
# `make render-cloud ARGS="--people=/tmp/p"` is the same. The packages come from scripts/cloud/setup-env.sh.
#
# A cloud picture is for layout: balloons, faces, framing, what is on screen, crashes. The Mac render stays the
# reference for the final look, and cloud pictures are never compared with the Mac goldens (game3d/tests/golden/):
# lavapipe differs from the Mac by more than their tolerance, so --golden and --golden-update are refused here.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ $# == 0 ]]; then
  sed -n '2,6p' "$0" | sed 's/^# \{0,1\}//'; exit 2
fi
if [[ "$(uname -s)" != Linux ]]; then
  echo "render_cloud: for Linux without a GPU; on the Mac run the flags directly (godot --path game3d -- …)" >&2; exit 2
fi
for a in "$@"; do
  case "$a" in
    --golden*|look-golden*)
      echo "render_cloud: refused — cloud renders are never compared with the Mac goldens (docs/design/look-check.md)." >&2
      exit 2 ;;
  esac
done
command -v godot >/dev/null || { echo "render_cloud: godot is not on PATH (scripts/cloud/setup-env.sh)" >&2; exit 2; }
command -v xvfb-run >/dev/null || { echo "render_cloud: xvfb-run is missing (scripts/cloud/setup-env.sh installs it)" >&2; exit 2; }
icd=$(ls /usr/share/vulkan/icd.d/lvp_icd*.json 2>/dev/null | head -1 || true)
[[ -n "$icd" ]] || { echo "render_cloud: Mesa lavapipe is missing (mesa-vulkan-drivers; scripts/cloud/setup-env.sh)" >&2; exit 2; }
# Only lavapipe: a stray GPU driver in the image must not pick another device and change the pictures.
export VK_ICD_FILENAMES="$icd"

screen=(-a -s "-screen 0 1920x1080x24")
if [[ "$1" == --* ]]; then
  godot --headless --path . --import >/dev/null 2>&1 || true
  # Dummy audio: the VM has no sound card, and ALSA's complaints would bury the run's own lines.
  exec xvfb-run "${screen[@]}" godot --path . --audio-driver Dummy --resolution 1280x720 -- "$@"
fi
cd ..
exec xvfb-run "${screen[@]}" "$@"
