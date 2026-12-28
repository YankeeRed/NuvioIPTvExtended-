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
- **More Like This shows what's already in your library.** Titles you have saved get the same little bookmark in the corner as in search.
  - The recommendations come from TMDB with other IDs than your add-ons use, so the app didn't recognize them. It now also compares the IMDb ID, or the name and year.
  - Pressing and holding such a poster now offers to remove it from the library, not to add it a second time. It works the same on the pages of actors and studios and in sagas. The bookmark follows the library badge setting for posters.
- **Sagas: no more doubled OVA names.** An older OVA that your add-on lists under the name of a newer one is now called by its place, like "OVA after season 2".
  - For KonoSuba, add-ons give the OVAs of 2016 and 2017 the name, picture and text of the ones from 2025. The newest one keeps the name. In new sagas Gemini is asked for the real name of the old ones, like God's Blessing on This Wonderful Choker!. The page of the show still looks the way your add-on sends it.
- **Sagas: Gemini answers much sooner.** The app asks the quick Gemini model first, instead of waiting up to two and a half minutes for one that hardly ever answered.
  - The quick model gets more room to think. The other one is only asked when the quick one is busy, and for one minute at most.
  - The weekly check for new titles uses the quick model, too.
