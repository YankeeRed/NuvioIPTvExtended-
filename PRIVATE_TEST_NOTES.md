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
- **Remove after watching works for every download.** Settings › Downloads › Remove after watching has a new choice, All downloads, so episodes and movies you downloaded yourself are deleted too once you've watched them. Anything you lock stays.
  - Before, it only removed episodes that Smart downloads had saved, and only while Home was open. Now it runs on every page, about 2 seconds after the video and the floating player are closed, and a message says what was removed. It also works with Smart downloads off.
  - If you had it on, it stays on Only Smart downloads until you pick All downloads. If that would delete something right away, you're asked first. Something you watched before downloading it stays until you watch it again. Files saved to a folder you picked, such as a USB drive, are never removed this way.
