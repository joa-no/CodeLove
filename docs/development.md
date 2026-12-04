# Development and validation

CodeLove's `main` branch is the stable public source. Use a temporary branch when the risk justifies isolation, then validate, consolidate related changes and remove the branch after integration. Preserve the published history and source revision references.

## Manual CI

The three build and export-validation workflows are deliberately dispatched manually. The separate Discord notification workflow responds to published releases or manual dispatch and never builds the app. The maintainer starts builds in GitHub Actions; do not create commits solely to trigger CI. The `build` workflow accepts an optional `build_name` input for the run title; the mode is included automatically (for example, `Development — Editor improvements`). Leaving the name empty produces `Development — CodeLove` or `Release — CodeLove`.

| Workflow | Scope |
| --- | --- |
| build | Development or full release validation (choose mode). |
| export-tests | Offline APK export regression suite, including signing identity and backup/restore, assets and APK validation. |
| export-smoke-test | Independent developer-side Gradle export and isolated signed test APK. |

Both build modes compile a signed Release-variant APK and matching unsigned APK/AAB runtime templates. Both verify APK signatures, manifests, editor/runtime separation, the reconstructed and customized AABs, per-game signing, bundletool validation and derived APK identity/assets, and packaged license and source notices.

- **development** (default): signed APK for device testing only. Does not generate publication audit reports, archive-only rebuilds, relink artifacts, standalone release AAB artifacts or native debug symbol archives. Temporary AAB templates and validation bundles are still built and checked.
- **release**: signed APK, corresponding source candidate, full dependency and license validation, archive-only rebuild, modified LGPL library test and native symbols. AAB output is optional in this mode.

Do not publish a development artifact as a release. Publish the corresponding source and required notices from the exact validated release revision. The release mode still includes a Debug rebuild of the extracted archive; it no longer builds a redundant separate Debug job.

The workflows use Ubuntu's packaged CMake and Ninja rather than executing a downloaded installation script. The Gradle distribution has its official SHA-256 pinned. The source-notice collector retries the official Maven Central mirror on transport failure and still verifies the downloaded archive checksum. A failure of both mirrors or a checksum mismatch remains a build failure.

## Android target API (1.4.0 development)

The standalone `embed` flavor targets Android 16 (API 36); the editor retains API 35 and both retain minSdk 23. The shared Gradle runtime builds supply both offline APK and AAB templates. Export manifest rewriting must preserve those SDK values. The manual workflows now check the actual exported APKs, decoded AAB manifests and an APK derived from a signed AAB for targetSdk 36 and minSdk 23.

The automatic SDK and manifest checks passed in the maintainer-dispatched development build #631 (commit `9f01996`). Device compatibility still requires validation. Before release, test game orientation (including tablets), fullscreen/system bars, touch, audio, networking, export and installation on Android 16, and retain compatibility checks on older Android versions. Meeting the target API requirement alone does not establish Play Console acceptance.

## File and export safeguards (1.4.0 development)

The export chooser displays only the three formats. After a format is selected, a background metadata-only SAF inspection checks for existing APK and AAB files, including nested directories and case-insensitive extensions. A clean project proceeds directly; if such files exist, a contextual dialog offers ignoring them (the primary action), including them, or cancellation. An unreadable project does not silently proceed. The final archive and size estimate use the same inclusion policy; by default, even packages added after inspection are excluded. The project files are never deleted or changed by this safeguard. The editor rejects malformed UTF-8 rather than silently replacing bytes, and keeps the existing manual-save model. Known non-text extensions (including media, archives, native binaries, fonts, compiled Lua and signing keys) cannot open as editable text, even when empty. Unknown extensions continue through content and UTF-8 validation. Image/audio viewing and .love playback/import retain their existing handling; files remain available for ordinary explorer operations. Signing-key dialogs are centered, limited to 440 dp width and use scrollable content when height is constrained. File icons recognize 145 extensions without extra dependencies. Build #631 passed the automated checks; this does not replace device testing.

## Editor recovery (1.4.0 development)

Manual save remains authoritative. Dirty tabs checkpoint a private draft approximately once per second while editing, on tab switches and when the editor is paused; periodic writes run off the UI thread. A draft is tied to its SAF tree/document identity and is removed after successful manual save. Reopening an accessible document offers recovery as an unsaved tab or explicit discard; external changes are still checked before saving. When a project reopens, one scrollable recovery dialog groups records by SAF document identity and offers direct recover/discard actions. A save journal can be reviewed and resolved in place before the draft decision. Recovery resolves the recorded path and verifies the document ID before restoring; unavailable or changed documents retain their recovery data. Closing the dialog keeps records for later review.

Before a direct SAF save truncates a document, the editor stages both original and intended bytes in a private, synced recovery record. A later read removes a resolved record only if the bytes match the previous or intended content. If they match neither, the user must explicitly choose to restore the previous bytes or keep the current file; the decision rechecks the document and the observed bytes before acting. No automatic write to the original occurs after process death. A failed restore retains the record. Runtime snapshot creation checks each file before copying or reusing its cached version; all three export formats check each included file before archiving. A document matching neither recorded version blocks the operation and identifies the affected file, without automatically modifying the original. Excluded export artifacts are not read. These new checks require a separate maintainer-dispatched build and device validation; they do not make external provider writes atomic or prevent unrelated concurrent file changes.

Both record types live in the app's private no-backup directory, use the existing 512 KiB editor limit and survive ordinary process termination. They do not survive clearing app data/uninstall, do not guarantee the last keystroke or power-loss durability, and need the same accessible document for in-place recovery. They are not a project backup. Validation still needs real Android tests for interrupted saves, process death, conflicts, storage failures, tab changes and successful cleanup.

## Lua syntax diagnostics (1.4.0 development)

The editor-only native bridge links to the same pinned LuaJIT used by LÖVE. It uses `luaL_loadbufferx` in text mode on a fresh parser state, without opening libraries or executing any chunk. Sora's diagnostic provider underlines an unambiguous reported token or the parser's line. For a lone identifier immediately before a reported local statement expecting an assignment, the UI labels the earlier line as a possible cause while retaining the actual parser location in details. Common messages are localized; the original LuaJIT message remains available in the details, and unfamiliar messages remain unchanged. A compact status row also covers empty EOF lines. Analysis starts after a 500 ms editing pause, runs off the UI thread with one job in flight, and ignores obsolete results after edits or tab changes. Non-Lua files are not analyzed. This is syntax analysis of the active document only, not semantic checking, linting, or runtime error detection. A parser failure or oversized file is reported as unavailable; it does not block save, play or export.

The native bridge and Java UI are editor-only and must not appear in exported APKs/AABs. The range mapping is covered by an SDK-free fixture. Development build #631 passed the diagnostic mapping and editor/runtime packaging checks. Device testing remains necessary for actual diagnostics across supported ABIs, including valid LuaJIT syntax, malformed code, EOF, UTF-8 and tab switching.

## Experimental Node Editor — visual prototype (1.4.0)

The separate `feature/node-editor` branch starts with a reversible visual mode beside Play. It keeps the existing tabs and Sora document instance. In Node mode the explorer starts hidden and opens as a left overlay through the header menu. Selecting a text file successfully, tapping outside or pressing Back closes the drawer. Drawer swipe gestures are disabled in Node mode; normal portrait gestures and the fixed landscape explorer remain unchanged. Entering requests landscape without changing the saved workspace orientation; leaving via the same control or Android Back restores the previous request. The orientation setting is unavailable during Node mode. If the system cannot provide landscape (for example, a constrained window), the canvas stays hidden. Resuming the activity preserves the temporary mode; a newly created activity starts in normal code mode.

The prototype shows a pannable, zoomable canvas for the active Lua file, with floating controls for adding, deleting and disconnecting nodes. The catalog contains love.load, love.update, love.draw and print in a searchable, categorized, theme-aware scrollable dialog. Compact header, tab strip and canvas controls apply only during Node mode; leaving it restores normal code-mode dimensions. Select and drag cards, tap an output then an input or drag between ports to connect. The model rejects duplicate events, cycles, occupied ports and cross-graph connections. Graphs are per file path and session-only, limited to 200 nodes per graph; they are lost when the activity is recreated. Zoom resets with the percentage control and the viewport resets when switching files. Non-Lua files remain selectable but have no diagram canvas. The selected print node has an editable literal text parameter (up to 1024 UTF-16 code units, with malformed surrogates rejected). The read-only Lua preview emits the three supported callbacks in deterministic order, includes dt in love.update, escapes literal strings, and reports actions outside event chains. The preview does not execute, save or replace any source. Disk persistence and applying generated code are not implemented yet. The ordinary Play action continues to run the saved project; manual code changes are not silently saved or overwritten. Theme and language changes reuse existing controls.

Manual validation on phone and tablet: enter from both saved orientations; verify the landscape lock through pause/resume, settings and playback; return via the button and Back; verify unsaved tabs, cursor, scroll and ordinary saving; switch Lua/non-Lua files and projects; check button-only Node drawer, normal explorer resize and both themes; pan and pinch, then reset zoom; add, move, select, connect, disconnect and remove nodes; edit a print parameter, preview the callback code, test special characters and disconnected-action warnings, and verify the original Lua stays unchanged. The manual workflow runs SDK-free graph and generation regression tests. The exact viewport and orientation behavior must be checked on Android, including constrained windows.

## Local checks without an Android build

From the repository root, with Python 3 and Pillow installed:

```sh
python3 tools/test_prepare_game_export.py
python3 tools/test_offline_apk_fixture.py
```

The `offline_apk_fixture.py` script is a developer-only test helper. It repackages the sample game archive in an APK fixture; it does not replace the Android application's production export pipeline, and its output is unsigned and unaligned.

Keep test scripts, dependency inventories, release source packaging and license/relink tools in the repository. Do not add signing keys, credentials or generated APKs to source control. Debug builds use the Android Gradle Plugin's default local debug key; official CI builds use the separate release signing credentials. Release-specific evidence belongs with the exact published release; historical evidence should not be relabelled as a new audit.

Before ending a maintenance cycle, check for obsolete files, unused code, redundant workflows, dependency and licensing changes, and outdated documentation. Keep release evidence and remove only obsolete temporary branches and test artifacts. Android UI and runtime changes still require a maintainer-dispatched build and device testing before a release. See [rebuild and relink instructions](rebuild-and-relink.md) and [dependency audit](dependency-audit.md).
