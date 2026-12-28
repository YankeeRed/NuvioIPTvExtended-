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
- **Sagas: OVAs with the same name are easy to tell apart.** They now say where they belong, like "OVA after season 2" and "OVA after season 3" for the two called Watch Out for Impostors!.
  - Your add-on gives them the same name, although they are different episodes. OVAs with a name of their own look as before.
- **Sagas: Gemini answers much sooner.** The app asks the quick Gemini model first, instead of waiting up to two and a half minutes for one that hardly ever answered.
  - The quick model gets more room to think. The other one is only asked when the quick one is busy, and for one minute at most.
  - The weekly check for new titles uses the quick model, too.
