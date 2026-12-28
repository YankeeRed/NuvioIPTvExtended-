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
- **An unsaved saga is no longer lost.** If your phone closes the app before you tapped Save, your new saga is still there when you open "Create your own" again. Before, the list was gone, and the button on a title's page asked Gemini for a new one without telling you.
  - It is kept until you save it or choose to leave without saving. There is one per profile: making a saga from another title's page replaces it.
- **Gemini knows which OVAs there are.** When you make a saga or tap "Fill in with Gemini", the app now tells Gemini which specials and OVAs your add-ons list for the series. So it can put the real ones in place, like KonoSuba's Bonus Stage after season 3, instead of guessing their names.
  - Only the titles, years and lengths of the specials are sent along. If they can't be read within 15 seconds, Gemini is asked without them, as before.
  - A film or OVA that is filled in no longer lands behind one from a later year in the release order. What is already on your list stays where it is: move it with the arrows.
- **OVAs that stayed "Not found" in a saga.** An OVA could stay "Not found" for good when the page was closed or changed while it was still being looked up. It is now looked up again, and if it is the same OVA under a slightly different name, the double goes away.
  - The app remembered "nobody has it" before it had looked through the specials of the series. Now it only remembers that once it has really looked everywhere.
- **OVAs and specials in sagas.** An OVA that is only listed as a special of its series, like KonoSuba's "God's Blessing on This Wonderful Choker!", is now found, with its own place in the watch order. It plays from there, is ticked off by itself, and the playlist goes through it too.
  - Titles that said "Not found" are looked up once more by themselves. You can also add one by hand: open the saga with the pencil, tap a series, and pick from "Add a special or OVA of this series". It goes right behind that series, and the arrows move it.
  - It is matched by name among the specials of the series in the same saga, so it depends on how your add-on or TMDB lists them. An OVA Gemini made up still isn't found; Gemini is now told not to guess.
- **No more doubles in your sagas.** A title that Gemini wrote in two different ways, like "KonoSuba: An Explosion on This Wonderful World!" and the same without "KonoSuba:", is now listed once.
  - The app kept them as two titles because the names weren't the same. Open a saga you already made with the pencil and tap Save, and its double is gone.
- **Sagas play like a playlist.** Press Play in a saga and the player goes on with whatever comes next in the order you picked, release or story order: after Black Clover episode 157 comes the film, and after the film episode 158.
  - It goes on by itself, after a countdown, when "Auto-play Next Episode" is on in the player settings. With it off you get a card with a Play button. The card also lets you skip to the next episode, and the X closes it.
  - A film only moves on after its very end, so a scene after the credits isn't cut off. Titles you have already seen are skipped, and so are ones that aren't out or weren't found.
  - If you start an episode somewhere else, the card also appears for sagas you made yourself, but nothing starts by itself. Built-in sagas have to be started from their own page once.
  - It waits for you when "Still watching?" or the sleep timer says so, and while the video is in the small floating window. In the middle of a season that is still airing it waits for the next episode. It doesn't work in an external player, in the mini player, with shuffle on, or for guests of a watch party.
