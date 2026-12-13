# RPG interface audit — reference-based source review
Evidence: user screenshot of walking screen shows flat gray surfaces, large rounded buttons, top summary clipped by scroll position and 0.28 km daily distance vs 0.00 quest progress. User reference shows luminous cyan rectangular window, ornamental corners, high contrast and clear rows. Latest inspected baseline 3b0920b. This audit covers native Kotlin UI paths, not live rendered screens. Actual motion is not observable in still images.
| Area | Source finding / correction | Device status |
|---|---|---|
| Global theme, login/onboarding | Default Material surface containers not overridden; explicit navy palette, primary action standard | BLOCKED |
| Home | Existing parallax, hunter-first order; shared luminous frame | BLOCKED |
| Drawer/tabs | Default selection styling; explicit navy/cyan selection and reduced tonal overlay | BLOCKED |
| Quest Hub | Mixed default buttons and card framing; unified SystemPanel/action | BLOCKED |
| Training journal/calendar | Separate card implementation; shared frame; date state retained | BLOCKED |
| Live workout | Dedicated HUD exists; shared frame for demo and fixed console, overview remains modal | BLOCKED |
| Popups, guides, input, rewards | Existing dialog looked angular rather than ornamental; luminous rectangular frame and one-pass unfold | BLOCKED |
| Walking | Default Card directly explains gray screenshot. Replaced all cards, prioritize session, action styling, confirm discard, reload objectives after imported steps/distance | BLOCKED |
| Gates/bosses, skill tree, inventory | Existing SystemPanel and item tiles; inherited frame/palette and rarity-specific popup | BLOCKED |
| Recovery, meals, achievements | Existing PanelCard uses shared SystemPanel; hydration actions standardized | BLOCKED |
| Loading/errors/permissions | Explicit palette, honest errors, pending states; OS permission dialogs exempt | BLOCKED |
The screenshot's progress discrepancy may be stale objectives after Health Connect import or another backend issue. Refresh on import/manual step save is fixed; live account data was not inspected, so no claim the discrepancy is fully resolved. No quest formula or database change.
Automated source gate rejects raw Material cards/dialogs and unapproved primary buttons; does not establish visual conformance, accessibility, or runtime motion. Reviewer must record screenshots and videos and mark each screen PASS/FAIL/BLOCKED. 
