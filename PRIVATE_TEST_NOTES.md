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
- **Full names in sagas.** Names are no longer cut off with "…" in a saga or while you edit one, so you can check what a title really is. A title that isn't found now also says that its name may be wrong or made up.
  - The edit page always shows the whole name, and "Found as" when your add-ons or TMDB call it something else. The saga's own page still leaves out the beginning that all titles share, but only when what is left says enough: "Legend of Crimson" stays short, "3 OVA" now comes with its full name.
  - Gemini sometimes invents a title, mostly for OVAs. To add the real one, tap the series on the edit page and pick it under Specials.
- **Delete ready-made sagas.** The sagas that come with the app can now be deleted, not just taken off Home. Hold one on Home, open it and tap the bin, or go to "Choose sagas", where one tap also deletes all the unchecked ones.
  - A deleted saga is also gone from "Choose sagas" and from the pages of its films and shows. What you watched stays watched.
  - It goes for the profile you are using. "Bring back deleted ones" under "Choose sagas" undoes it. Your own sagas are still deleted with the pencil, for good.
- **Upcoming shows each series once.** The Upcoming row on Home now lists only the next episode of a show, not all the ones after it too.
  - When several episodes come out on the same day, the first of them is shown. As soon as it is out, the next one takes its place. The calendar still has every episode.
- **An unsaved saga is no longer lost.** If your phone closes the app before you tapped Save, your new saga is still there when you open "Create your own" again. Before, the list was gone, and the button on a title's page asked Gemini for a new one without telling you.
  - It is kept until you save it or choose to leave without saving. There is one per profile: making a saga from another title's page replaces it.
- **Gemini knows which OVAs there are.** When you make a saga or tap "Fill in with Gemini", the app now tells Gemini which specials and OVAs your add-ons list for the series. So it can put the real ones in place, like KonoSuba's Bonus Stage after season 3, instead of guessing their names.
  - Only the titles, years and lengths of the specials are sent along. If they can't be read within 15 seconds, Gemini is asked without them, as before.
  - A film or OVA that is filled in no longer lands behind one from a later year in the release order. What is already on your list stays where it is: move it with the arrows.
- **OVAs that stayed "Not found" in a saga.** An OVA could stay "Not found" for good when the page was closed or changed while it was still being looked up. It is now looked up again, and if it is the same OVA under a slightly different name, the double goes away.
  - The app remembered "nobody has it" before it had looked through the specials of the series. Now it only remembers that once it has really looked everywhere.
