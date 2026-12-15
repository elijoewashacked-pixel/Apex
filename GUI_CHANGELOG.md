# GUI Changelog — 0.4.0-alpha

- Removed synthetic anti-cheat test buttons and server command sending.
- Added separate Movement, Combat, Visuals, and Player tabs.
- Added animated sidebar selection and active module counts.
- Kept rounded cards, animated accent hues, hover glow, and click feedback.
- Added a compact HUD overlay that lists enabled modules.


## 0.6.8-alpha performance update

- Replaced the per-pixel RGB perimeter path with a fixed number of edge/corner fills per layer.
- Paused module tick work while the Apex menu is open.
- Skipped world overlay and block-scan work while the menu covers the world.
