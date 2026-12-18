# Mitra Android installation and signing

## Launcher icon
The Android launcher uses a purpose-built adaptive icon: midnight navy background, a teal circular outline, a white M monogram and a small warm-gold accent. Both standard and round launcher icon resources are configured in the manifest.

## APK signature and installation
The CI debug APK is signed with Android's automatically generated debug certificate. It is suitable for controlled sideload testing, but it is not a Play Store release identity. Android may still show an unknown-source, Play Protect, or OEM security warning. The app cannot suppress or bypass those platform checks, and a CI signature check cannot guarantee that a particular phone will permit installation.

Install only if you trust the source and Android's security scan permits it. If Android explicitly blocks the package as harmful, do not bypass that block; report the exact warning text and device model for investigation.

## Stable release signing
For a distributable release, create a private Android upload/release keystore and store it only in GitHub Actions secrets. Never commit a keystore or passwords to this repository. The CI workflow can be extended to use a dedicated protected signing secret once the owner configures it. Until then, the verified artifact remains the debug-signed QA APK.

## Updating an existing installation
Android accepts an in-place update only when the installed app has the same application ID and is signed with the same certificate. A different signing key generally requires uninstalling the previous build first, which removes that app's local data. Do not uninstall an existing installation until its data is backed up.
