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
- **Full names in sagas.** Names are no longer cut off with "…" in a saga or while you edit one, so you can check what a title really is. A title that isn't found now also says that its name may be wrong or made up.
  - The edit page always shows the whole name, and "Found as" when your add-ons or TMDB call it something else. The saga's own page still leaves out the beginning that all titles share, but only when what is left says enough: "Legend of Crimson" stays short, "3 OVA" now comes with its full name.
  - Gemini sometimes invents a title, mostly for OVAs. To add the real one, tap the series on the edit page and pick it under Specials.
- **Delete ready-made sagas.** The sagas that come with the app can now be deleted, not just taken off Home. Hold one on Home, open it and tap the bin, or go to "Choose sagas", where one tap also deletes all the unchecked ones.
  - A deleted saga is also gone from "Choose sagas" and from the pages of its films and shows. What you watched stays watched.
  - It goes for the profile you are using. "Bring back deleted ones" under "Choose sagas" undoes it. Your own sagas are still deleted with the pencil, for good.
- **Upcoming shows each series once.** The Upcoming row on Home now lists only the next episode of a show, not all the ones after it too.
  - When several episodes come out on the same day, the first of them is shown. As soon as it is out, the next one takes its place. The calendar still has every episode.
