# Offline Android App Bundle export (development)

Target: CodeLove 1.2.4, planned for public release 1.3.0. No remote build service, external SDK or network access is required for the intended on-device export. The existing APK and .love exporters must remain functional.

## Approved user flow

Export opens a single format chooser: LÖVE (.love), Android APK (.apk), Android App Bundle (.aab). LÖVE goes directly to the destination picker; APK and AAB open independent configuration panels. Remove the duplicate .love action from the APK panel when the chooser is connected. AAB includes the supported runtime ABIs for device-specific delivery by Google Play, without direct installation.

## Shared runtime template (first development step)

Build unsigned embedNoRecord APK and AAB from the same source, Gradle properties, placeholder and native runtime. The AAB is a base-module bundle with protobuf manifest/resources, not a renamed APK. The internal overlay produced by tools/prepare_aab_template.py retains the bundle-specific contents and an index of native entries (path, size, SHA-256). Every native library must match the existing APK template byte for byte. Do not ship a second copy of these libraries. The Java OfflineAabTemplate reconstructor verifies the versioned tab-separated index, library hashes and source revision against the current APK template before writing an unsigned base bundle. The internal index never appears in the reconstructed AAB.

Preserve runtime license assets, source revision, and all other bundle metadata. Optional native debug-symbol metadata is omitted from the internal template to avoid shipping large debug files inside CodeLove. The original Gradle bundle retains its debug symbols. No new library or dependency is introduced by this preparation step.

Run fixture tests with:

    python3 -m unittest discover -s tools -p 'test_prepare_aab_template.py' -v

The existing manual Android build workflow now prepares the unsigned APK and AAB together, runs both fixture suites, reconstructs a real AAB with the production Java core, compares every non-debug-symbol file with the original by size and SHA-256, and validates both bundles with the pinned host-side bundletool 1.18.3. After the real-template, customized-bundle and signing checks pass, the workflow packages the verified overlay in the editor-only asset offline/embed-aab-overlay.zip; it checks that the signed editor contains the same overlay, correct source revision and runtime notice without duplicated native libraries. No automatic workflow trigger, additional Android dependency or user-facing AAB option is introduced by this step. Real Gradle reconstruction and bundletool validation passed in manual run 46940432386.

## Manifest editing (development)

OfflineAabManifest implements a bounded, targeted protobuf XML rewrite based on AAPT2's Resources.proto. It changes package, label, version, GameActivity orientation, managed permissions, AndroidX Startup authority and receiver permission, and can remove both icon attributes. Other manifest fields remain intact. The same identity validation is reused; AAB additionally enforces the Play version-code ceiling. The game assembly core now reads the five drawable/love PNG paths from the compiled protobuf resource table, preserves the table and adaptive-icon XML, replaces only the PNG payloads, or removes both manifest icon attributes for the Android default. It reuses the APK archive validation and rejects game/runtime asset collisions before streaming a customized unsigned AAB in a single pass. Fixture tests cover the 48 orientation/permission combinations and malformed inputs. Manual CI now validates real customized default/custom-icon bundles, checks their decoded manifests, verifies native libraries, resources and license notices, and generates universal APK sets with bundletool. The customized AAB validation passed in manual run 46948655906.

## Game-owned AAB signing

OfflineAabSigner builds a standard JAR signature (SHA-256 manifest and section digests, detached RSA CMS signature) using the existing Bouncy Castle dependencies and a game-owned PKCS#12 key. It rejects pre-signed inputs, verifies all payload entries against the intended certificate before publishing, and removes incomplete private temporary output. OfflineAabExportPipeline connects the signer and assembly to the Android context, obtains the existing validated APK runtime, stages the bundled overlay in the private export directory, reuses the icon generator and game PKCS#12 alias, and removes intermediate files. The Android export coordinator and format chooser now connect this pipeline to the editor. AAB and APK open format-specific views of a shared configuration form, retain the same saved identity and signing key, and AAB does not overwrite the saved APK architecture. AAB uses all runtime ABIs, saves via SAF with byte-for-byte verification and never offers direct installation. The .love option uses the project name and its existing archive flow without Android configuration. Android UI and end-to-end validation remain pending. Manual CI checks repeated signing identity, wrong-password rejection, tampered payload rejection, independent jarsigner verification and bundletool validation using a disposable key. Host and Android validation of signing and pipeline integration remain pending. The source-candidate rebuild and LGPL relink scripts regenerate the matching overlay, rather than reuse generated binaries from a different runtime. No UI or exporter pipeline is connected yet.

    python3 -m unittest discover -s tools -p 'test_aab_manifest.py' -v

Schema: https://android.googlesource.com/platform/frameworks/base/+/master/tools/aapt2/Resources.proto

    python3 -m unittest discover -s tools -p 'test_reconstruct_aab_template.py' -v

## Remaining release gates

- Protobuf manifest edits: package, version, name, orientation, permissions, icon and package-specific authorities.
- Preserve compiled resource IDs, adaptive icons and all native ABIs; validate asset paths and reject runtime collisions.
- Reuse the game's PKCS#12 signing identity; implement JAR signing and verify all entries. Google Play App Signing may use a different app signing certificate from the upload certificate; explain this when distributing APK and AAB for the same game.
- Validate via bundletool validate and generate/install APK sets on Android, including native alignment and runtime notices.
- Complete the selector and separate panels, error/progress feedback, and document save verification.
- Retest APK and .love paths and perform a source/license/repository audit.
- Play Console acceptance is not established by bundletool validation alone.

References: https://developer.android.com/build/building-cmdline and https://developer.android.com/build/include-native-symbols
