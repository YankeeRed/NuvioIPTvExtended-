# Private test build notes

<!--
Private test notes: what's changed on dev since the last private test build (Build Private Test
App). Every change gets the same line here AND in TEST_NOTES.md. When the "What changed" box is
left empty, the private test build uses this list (headings with nothing under them are left out)
and then removes the lines it used, so the next one only shows what's new since. Typing in the box
uses the box instead and leaves this file alone.

How to write a change (the app shows it with a Simple / Advanced choice):
- **Short title.** What it means for the person using the app, in plain English.
  - Indented lines are the Advanced part: how it works, limits, what caused a bug.
Keep every item on one line.
-->

## Live TV

## Recordings

## Faster and lighter

## Sports

## Other
- **Update alerts.** Your phone shows a notification when a new version of Nuvio is ready, even if the app is closed. Tap it to update. You can turn this off in About › Notify about updates.
  - Nuvio checks for a new version about every 3 hours with a background job. Android may delay it to save battery, and force-stopping the app pauses it until you open Nuvio again.
  - Each version is announced once. Versions you chose to skip are not announced.
  - With the VPN in Full app mode, the check waits until the VPN is connected.
- **Clearer release notes.** They now list only what changed in the update, in plain English. Tap Advanced for the full explanation of each change.
  - Before, the list was never emptied after a build, so the oldest notes stayed at the top. Each build now removes the notes it has published.
  - If you skip some updates, the notes of the builds you missed are shown too, newest first.
