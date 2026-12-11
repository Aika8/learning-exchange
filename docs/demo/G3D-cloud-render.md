# G3D cloud render — pictures without a GPU (2026-12-10)

Cloud sessions and CI ran Godot `--headless`, which draws nothing, so the render flags of `game3d` worked only on
Aika's Mac. Now `make render-cloud ARGS="…"` (`game3d/tools/render_cloud.sh`) runs them in a virtual X screen (Xvfb)
through Mesa's software Vulkan (lavapipe): the same Forward+ renderer, ink outline and post effects as on the Mac.
`scripts/cloud/setup-env.sh` installs the packages; how an agent uses it: `game3d/README.md`.

Proved in Docker on the Mac (Ubuntu 24.04, Godot 4.7.2 from its GitHub release as in CI, 10 cores, 6 GB limit).

## Mac and cloud side by side

![](g3d-cloud-render/side-by-side.jpg)

Left the Mac golden views (`game3d/tests/golden/`), middle the cloud render of the same key view without the CC0
assets (polyhaven is not on the cloud allowlist), right the difference ×4. What differs:

- **Outlines**: 1-px jitter along the ink edges (the diff is mostly lines).
- **Shadows**: one shadow under the right-hand roof of the harbour square is lighter.
- **Animation phase**: the windmill's sails stand elsewhere — at 3–6 fps the game clock advances in big steps.
- **Glow** on the crypto neon is a little different at the edges.
- Shaders, the palette, the ink and the post effects themselves are the same; the people, the HUD and the comic pages
  are the same.

Against the Mac goldens: mean 0.005–0.023, up to 5.5 % changed pixels (their tolerance: 0.006 and 0.8 %). Two cloud
runs differ from each other by as much (0.015 on the square) — unless the run uses `--fixed-fps 60`: then they are
pixel-identical, and x86_64 vs arm64 differ by mean 0.0001. So a cloud golden set is possible, but it is its own,
never the Mac's.

## What the cloud sees

| `make render-cloud ARGS="make sheet-check ROLE=captain"` | Mara's plan panel (a playtest step) |
|---|---|
| ![](g3d-cloud-render/sheet-captain.jpg) | ![](g3d-cloud-render/plan.jpg) |

The Exchange hall during the first order:

![](g3d-cloud-render/hall.jpg)

## Measurements (arm64 Docker; x86_64 ran only under emulation, ~5× slower — not timed on a real x86 VM)

| Run | Time | Peak memory |
|---|---|---|
| packages (apt, x86_64) | 29–36 s once; a re-run of `setup-env.sh` 0–5 s | 434 MB on disk with Godot's libs |
| import, no assets | 2.4 s | 0.8 GB |
| import with `make assets` | 27 min (texture compression on the CPU) | 1.2 GB |
| `--views`, all 57 | 141 s (≈ 2.5 s a view, 4–6 fps) | 3.0 GB |
| `--views --only=harbour` through the wrapper | 21 s | — |
| `--people` | 13 s | 2.7 GB |
| `--talk`, 59 pages | 196 s | 3.5 GB |
| `sheet-check ROLE=captain` | 14 s | — |
| one golden key view (`--golden --only=<island>`) | 9–15 s; with `--fixed-fps 60` 70–80 s | 2.3–2.7 GB |
| all 8 golden key views in one process | 55 min | 3.2 GB |

The Compatibility renderer (`--rendering-driver opengl3`, llvmpipe) also draws, at the same speed and a third of the
memory, but without the ink outline and the post effects: not used.

## Found on the way (not fixed here)

1. `--golden` slows down island after island in one process: 8 islands 55 min, each alone ≈ 11 s (`--views` keeps
   one scene and does not). Probably the previous island's scene stays alive.
2. The playtest's waits are real time (20 s for a scene, 5 s for a panel). At 3–6 fps they run out: the day stopped
   at the menu. With the waits raised to 120 s it passed menu, provisions, Mara and the hall, then failed at the first
   order: the exchange filled 256, the day log 188 — the hall shows **two** market orders of 313 (№147829, №148935).
   Under slow frames the order went out twice: the bot's click repeated, or the game can send twice. Worth a look.
