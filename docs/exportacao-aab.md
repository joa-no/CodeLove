# Offline Android App Bundle export (development)

Target: CodeLove 1.2.4, planned for public release 1.3.0. No remote build service, external SDK or network access is required for the intended on-device export. The existing APK and .love exporters must remain functional.

## Approved user flow

Export opens a single format chooser: LÖVE (.love), Android APK (.apk), Android App Bundle (.aab). LÖVE goes directly to the destination picker; APK and AAB open independent configuration panels. Remove the duplicate .love action from the APK panel when the chooser is connected. AAB includes the supported runtime ABIs for device-specific delivery by Google Play, without direct installation.

## Shared runtime template (first development step)

Build unsigned embedNoRecord APK and AAB from the same source, Gradle properties, placeholder and native runtime. The AAB is a base-module bundle with protobuf manifest/resources, not a renamed APK. The internal overlay produced by tools/prepare_aab_template.py retains the bundle-specific contents and an index of native entries (path, size, SHA-256). Every native library must match the existing APK template byte for byte. Do not ship a second copy of these libraries. The Java OfflineAabTemplate reconstructor verifies the versioned tab-separated index, library hashes and source revision against the current APK template before writing an unsigned base bundle. The internal index never appears in the reconstructed AAB.

Preserve runtime license assets, source revision, and all other bundle metadata. Optional native debug-symbol metadata is omitted from the internal template to avoid shipping large debug files inside CodeLove. The original Gradle bundle retains its debug symbols. No new library or dependency is introduced by this preparation step.

Run fixture tests with:

    python3 -m unittest discover -s tools -p 'test_prepare_aab_template.py' -v

The existing manual Android build workflow now prepares the unsigned APK and AAB together, runs both fixture suites, reconstructs a real AAB with the production Java core, compares every non-debug-symbol file with the original by size and SHA-256, and validates both bundles with the pinned host-side bundletool 1.18.3. After the real-template, customized-bundle and signing checks pass, the workflow packages the verified overlay in the editor-only asset offline/embed-aab-overlay.zip; it checks that the signed editor contains the same overlay, correct source revision and runtime notice without duplicated native libraries. The workflow remains manual, and no new Android library is required. Real Gradle reconstruction and bundletool validation passed in manual run 46940432386.

## Manifest editing (development)

OfflineAabManifest implements a bounded, targeted protobuf XML rewrite based on AAPT2's Resources.proto. It changes package, label, version, GameActivity orientation, managed permissions, AndroidX Startup authority and receiver permission, and can remove both icon attributes. Other manifest fields remain intact. The same identity validation is reused; AAB additionally enforces the Play version-code ceiling. The game assembly core now reads the five drawable/love PNG paths from the compiled protobuf resource table, preserves the table and adaptive-icon XML, replaces only the PNG payloads, or removes both manifest icon attributes for the Android default. It reuses the APK archive validation and rejects game/runtime asset collisions before streaming a customized unsigned AAB in a single pass. Fixture tests cover the 48 orientation/permission combinations and malformed inputs. Manual CI now validates real customized default/custom-icon bundles, checks their decoded manifests, verifies native libraries, resources and license notices, and generates universal APK sets with bundletool. The customized AAB validation passed in manual run 46948655906.

## Game-owned AAB signing

OfflineAabSigner builds a standard JAR signature (SHA-256 manifest and section digests, detached RSA CMS signature) using the existing Bouncy Castle dependencies and a game-owned PKCS#12 key. It rejects pre-signed inputs, verifies all payload entries against the intended certificate before publishing, and removes incomplete private temporary output. OfflineAabExportPipeline connects the signer and assembly to the Android context, obtains the existing validated APK runtime, stages the bundled overlay in the private export directory, reuses the icon generator and game PKCS#12 alias, and removes intermediate files. The Android export coordinator and format chooser now connect this pipeline to the editor. AAB and APK open format-specific views of a shared configuration form, retain the same saved identity and signing key, and AAB does not overwrite the saved APK architecture. AAB uses all runtime ABIs, saves via SAF with byte-for-byte verification and never offers direct installation. The .love option uses the project name and its existing archive flow without Android configuration. The signing, pipeline compilation and overlay packaging passed in manual run 46965005591. The chooser was redesigned and compiled in run 46974089257; Android screenshots confirmed the frame-free chooser and AAB configuration panel in portrait dark mode. Commit 8b1e088 reduces the chooser icon size, pending device validation. Manual CI checks repeated signing identity, wrong-password rejection, tampered payload rejection, independent jarsigner verification and bundletool validation using a disposable key. Manual run 46984204171 passed invalid-game rejection, UTF-8 asset handling, JAR signature verification and signed bundle validation; its additional derived-APK check failed without identifying the exact command. Manual run 46993805260 passed the expanded development checks, including the SDK ApkVerifier certificate comparison, UTF-8 asset verification in the derived APK, signed bundle validation and editor APK packaging. The first attempt was interrupted by HTTP 429 from Maven Central; the rerun succeeded without code changes. The source-candidate rebuild and LGPL relink scripts regenerate the matching overlay, rather than reuse generated binaries from a different runtime. A device-exported test AAB from revision df65615b792770cc8d705d1154ccda4d07a28afd was independently checked with JDK jarsigner and keytool and ZIP CRC validation: the signature matches the supplied disposable game key, all three runtime ABIs and nonempty runtime notices are present, and the embedded source revision is correct. The internal overlay index and placeholder game are absent. Independent bundletool validation and installation of an APK derived from this device-exported AAB remain pending; other device scenarios have not yet been confirmed.

    python3 -m unittest discover -s tools -p 'test_aab_manifest.py' -v

Schema: https://android.googlesource.com/platform/frameworks/base/+/master/tools/aapt2/Resources.proto

    python3 -m unittest discover -s tools -p 'test_reconstruct_aab_template.py' -v

## Identity defaults (development)

Both Android export forms display the project name, `com.example.mygame`, `1.0.0` and `1` as muted hints rather than prefilled text when no custom value is saved. The hint disappears on focus and returns when the empty field loses focus. Saving, validation, signing-key management and generation resolve the same fallback value for empty fields; custom saved values remain editable. Values equal to the default are treated as defaults, including previously saved prefilled values. Device validation is pending.

## Android export form refinement

Both APK and AAB forms use the neutral secondary-button palette for Save (unchanged full width, height and icon) and a 40 dp close control matching Settings. Closing dismisses the form through its existing cleanup path without invoking Save or Generate. The primary export button is unchanged. Device validation of these changes and the identity placeholders is pending.

## Remaining release gates

Development run 47002819531 passed after the chooser icon adjustment. The user confirmed portrait/landscape, light/dark themes, default/custom AAB icons, wrong-password rejection, and normal APK and .love export behavior. The device-exported custom-icon AAB at revision e5d1bf9c925908cc1af30ef4e97c532baa33a845 was independently checked for all 115 ZIP entries, JAR signature, matching game certificate and runtime licenses. The signed file measured 22,827,057 bytes.

The final code review found that the AAB size estimate counted APK native-library sizes, overstating the compressed bundle. Version 2 of the internal runtime index now stores a build-time estimate of the compressed runtime (excluding the placeholder and optional debug symbols). Android reads the first overlay entry without scanning the APK libraries. Project assets are still estimated before compression, and final signature/icon/ZIP overhead may vary. Fixture coverage checks the estimate for stored native libraries, reading it from Java, and rejecting invalid estimates. This internal metadata is never copied to exported bundles.

- Development run 47010240014 passed after the audit adjustment. The user confirmed the AAB estimate of approximately 23 MB against a displayed file size of 21.8 (the file manager may use MiB). Recheck the development workflow after the identity and form refinements; verify the new controls, default and custom identities, cancellation and saved APK architecture preservation on Android.
- Independently validate a bundle exported on Android with bundletool and jarsigner, inspect native libraries and licenses, and generate/install an APK set for a disposable game.
- Google Play App Signing may use a different app signing certificate from the upload certificate. Preserve the original PKCS#12 key and password; a locally signed APK is not necessarily update-compatible with the version delivered by Google Play.
- Complete the release-mode source archive rebuild, dependency/license audit and modified-library checks before publication of 1.3.0.
- Play Console acceptance is not established by bundletool validation alone.

References: https://developer.android.com/build/building-cmdline and https://developer.android.com/build/include-native-symbols
