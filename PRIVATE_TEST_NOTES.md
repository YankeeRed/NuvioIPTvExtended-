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
- **Subtitles no longer start in a random language.** Your subtitle choice for a show is now found again by its language and name. If you pick English "Signs & Songs" in one episode, the next one starts with it too, or follows your preferred language when it isn't there.
  - The app used to go by the track's number in the file. Another release has its tracks in another order, so the same number could be Vietnamese.
  - If you picked full subtitles, a track with only signs and songs is now used only when there is nothing else in that language.
