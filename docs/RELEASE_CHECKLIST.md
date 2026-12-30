# Release 1.0.0: technical checks

What the owner still has to do is in OWNER_CHECKLIST.md. These checks run in `scripts/release.sh` for both editions.

- [x] Build debug and verification APKs, unsigned production APK and unsigned Android App Bundle.
- [x] Verify debug and verification APK signatures with apksigner.
- [x] Check the production APK manifest for unexpected permissions and exported components. No internet permission was present.
- [x] Check APK and bundle for test code, test data, secret patterns, ARM architectures and 16 KB native library alignment.
- [x] Check the release APK with zipalign and verify all entries in release/SHA256SUMS.
- [x] Verify both design manifests and all 447 matrix source and design references.
- [ ] Complete physical-device verification, including OCR latency and camera capture.
- [ ] Resolve outstanding screen review items.
- [ ] Sign the production artifacts with the owner's key and verify the signing certificate.

The packaging checker initially reported a Robolectric string. DEX disassembly showed a Class.forName probe in Tink's shaded protobuf Android class. The checker now distinguishes that literal from class descriptors and R8 class mappings. A negative control using a fake Robolectric mapping failed as intended. Both real archives passed. These checks cover the offline artifacts only.
