# Zenvyra — complete brand and package replacement

**Product name:** Zenvyra  
**Slogan:** Privacy that moves with you.  
**Android namespace / application ID:** `com.zenvyra.app`

This source tree has been renamed throughout from the previous product identity. The Android package, Kotlin and AIDL packages, source directory paths, application class, Compose root, reusable button/theme identifiers, resource theme, MMKV store ID, worker/log identifiers, CI artifact labels, signing environment-variable names, documentation, and screenshots use Zenvyra naming.

The former product-specific deep-link scheme was removed. Standard supported proxy/import schemes remain.

## Installation consequence

Because the application ID is now `com.zenvyra.app`, Android treats Zenvyra as a separate application. It cannot update an installation signed and installed under the previous application ID. Existing app data is not automatically migrated.

## Build note

Build with the included Gradle wrapper and GitHub Actions workflow. The source package was statically checked for stale previous-brand strings and archive integrity. A Gradle build/test run was not completed in the preparation environment because the Gradle distribution host could not be resolved.
