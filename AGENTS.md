# Demand Register Gram Panchayat

This repository is the shared source for Demand Register changes requested from any device. Use the latest published GitHub release and its source tag to identify the current version. Inspect the default branch for unreleased work before changing it.

## Build and publish

- When the maintainer asks to compile and publish, advance the Android version name to the next suitable version and increment the version code. Keep the existing application ID and signing identity for upgrades.
- Build and verify the APK. Push the matching source, create a tagged GitHub release, attach the APK, write release notes describing the changes, and mark the release latest.
- Keep all mockup images, survey/design `.md` documents, and detailed user-requested change summaries committed under `docs/mockups/` (never including real credentials, usernames, passwords, or tokens) and embed/link them directly in every GitHub Release's notes so anyone viewing the release sees the full visual context and exact changes.
- Keep the GitHub Pages project site under `docs/` up to date for the release. Its download link should continue to point to GitHub Releases Latest. Verify the published page, source tag, and downloadable APK.
- Update the Demand Register GitHub Project with the requested work and link the corresponding release when it is published.
- Keep production Firebase configuration and credentials outside this public repository. Keep new accounts restricted to their own Firestore records and preserve legacy account access. Deploy rules only when the requested feature needs a rules change.

## Project links

- Source and release history: https://github.com/sasydasari143-eng/demand-register
- Latest source tag, APK and release notes: https://github.com/sasydasari143-eng/demand-register/releases/latest
- Public project site: https://sasydasari143-eng.github.io/demand-register/
- GitHub Project board: https://github.com/users/sasydasari143-eng/projects/1
