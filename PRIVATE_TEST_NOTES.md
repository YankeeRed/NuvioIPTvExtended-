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

- **Downloads start right away.** A movie or episode no longer waits at 0 B until every subtitle is saved. The video starts first and the subtitles are saved beside it, your own languages first.
  - Add-ons can offer hundreds of subtitles for one movie. They were all fetched before the video was even asked for, which could take many minutes.
  - Until the first data comes, the download now says what it waits for: the source's answer, or why it has to try again.
  - The settings and folder buttons at the top of Downloads were black on black and can be seen again, as can the same kind of buttons on other pages.
