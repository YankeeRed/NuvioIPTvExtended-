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
- **Create your own saga: one question to Gemini does it all.** A new saga comes complete and in order, so it no longer has a Fill in with Gemini button. **Start over** throws the list away and lets you ask again.
  - The old button only added what was missing, so a mixed-up list stayed mixed up, whatever Gemini answered.
  - Sagas you saved or build by hand have **Sort with Gemini** instead. It adds what is missing and takes over Gemini's order. Titles you added stay, and titles you took out stay out.
  - The weekly check still only adds new titles and leaves your order alone.
