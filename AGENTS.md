# Repository instructions

## Project

NekoDrama is a standalone Android phone and TV app for Asian dramas.
Preserve the name and tagline: "Asian dramas, without the drama."

## Working in this repository

- Read the README and inspect the current tree before making changes.
- Keep changes focused and preserve existing behavior unless asked otherwise.
- Do not add credentials, private API keys, or secrets to tracked files.
- Do not use undocumented endpoints, bypass DRM, authentication, subscriptions,
  regional restrictions, or other access controls.
- Only implement a provider when its official documentation explicitly supports
  the intended integration and playback method. Treat watch-page links as links,
  not direct media streams.
- Preserve touch and TV remote navigation.
- Add or update offline tests for behavior changes. Do not claim playback works
  unless it has been tested on a supported device.
- Run the repository's relevant checks before committing and report any checks
  that could not be run.

## Current repository state

The Android app uses the platform player. Confirm scope before adding a provider or a new dependency stack.
