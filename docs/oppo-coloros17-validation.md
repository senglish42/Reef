# TideFocus OPPO / ColorOS validation

This fork is a derivative of Reef. Upstream source: https://github.com/aload0/Reef

## Build validation
- Assemble debug and release APKs with the repository GitHub Actions workflow.
- Verify application ID is `com.senglish42.tidefocus`.
- Verify launcher label and icon are distinct from upstream Reef.
- Verify About screen contains a prominent upstream attribution link.

## Physical-device validation: OPPO Find X6 / ColorOS 17
- Install alongside the original Reef without replacing it.
- Grant Accessibility and Usage Access permissions.
- Confirm the Accessibility service connects and blocks a selected test app.
- Reboot and unlock the device; confirm the Accessibility setting remains enabled and service reconnects.
- Test OPPO battery/background restrictions and the Recents task lock.
- Use Close All / clear recent apps, then confirm service recovery or a clear diagnostic warning.
- Leave the app idle for 24 hours and repeat blocking checks.
- Test app update and device restart without losing user settings.

## Safety and limitations
- The app must never claim a block is active unless the Accessibility service is connected.
- The app cannot silently grant or restore Accessibility permission; Android controls this setting.
- OPPO firmware may still terminate background processes. User-facing guidance must remain explicit about required system settings.
- Do not uninstall the original Reef or migrate its private data automatically. TideFocus has a distinct package ID and uses separate app storage.
