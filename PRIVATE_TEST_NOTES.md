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
- **Sagas: no OVA gets left out anymore.** When Gemini skips an OVA your add-on lists, or writes two that came out together as one title, the app now adds them itself.
  - For KonoSuba, one title from 2025 was enough for the app to think both OVAs of that year were there. It now checks each by its name.
  - It does this with what your add-on said before Gemini was asked, so a slow add-on doesn't matter. What you took out by hand stays out: use Start over to get it back.
