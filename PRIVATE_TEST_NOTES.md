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
- **Episodes left is right again.** The number in Continue Watching now includes the episode on the card, so a show with one new episode says 1 EP left instead of 0.
  - It used to count only the episodes after the one on the card. The episode list is now also read again every 6 hours, so new episodes show up when the app stays open for days.
- **New episodes are easier to notice.** A card you've just started keeps saying New for a week, and new-episode alerts no longer get lost.
  - Android can run an alert hours late, and opening Nuvio before that cancelled it. Now it's shown when you open the app, up to a day late, unless you already started the episode. Alerts come at 9:00, or when the episode comes out if that's later. They need Settings › Notifications to be on.
- **Remove after watching works for every download.** Settings › Downloads › Remove after watching has a new choice, All downloads, so episodes and movies you downloaded yourself are deleted too once you've watched them. Anything you lock stays.
  - Before, it only removed episodes that Smart downloads had saved, and only while Home was open. Now it runs on every page, about 2 seconds after the video and the floating player are closed, and a message says what was removed. It also works with Smart downloads off.
  - If you had it on, it stays on Only Smart downloads until you pick All downloads. If that would delete something right away, you're asked first. Something you watched before downloading it stays until you watch it again. Files saved to a folder you picked, such as a USB drive, are never removed this way.
