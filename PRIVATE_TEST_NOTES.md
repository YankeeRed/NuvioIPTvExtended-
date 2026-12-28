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
- **Tidier sagas from Gemini.** The same OVA no longer shows up twice with different years, leftovers like "show S0" are gone, and more OVAs are found.
  - When your add-on gave no date for an OVA, Gemini was told the year of the show instead. It now writes the real year, and two entries that turn out to be the same OVA become one.
  - Gemini is now told when each season began, so a 2024 season should no longer end up behind a 2025 OVA. The order is still Gemini's, so look it over before you save.
  - An OVA named after its show ("Work of Art" or "Works of Art") is matched by the part of its name that is its own.
