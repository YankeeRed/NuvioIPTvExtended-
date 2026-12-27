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
- **Sagas can split a series by episodes.** For a film that belongs in the middle of a long series: Black Clover episodes 1–157, then the film, then episode 158 and later. "Next stop" sends you to the film at the right moment, and every part has its own progress.
  - Gemini splits a series this way when fans clearly do. To do it yourself, edit your saga, tap the series and type the episodes. The rest gets its own stop, and you move the film in between with the arrows.
  - Episodes are counted from the very first one through all seasons, without specials, because sites cut long series into seasons differently. Check the numbers Gemini gives.
  - "Fill in with Gemini" doesn't split a series that is already on your list: make the saga again, or split it by hand.
- **Sagas find films that are split into parts.** "Infinity Castle Part 1" was "not found", because add-ons call it just "Infinity Castle". It is found now, also in sagas you already saved.
  - Only the first part is matched without its number, and only in the same year, so a second part isn't mixed up with it.
- **Sagas get remakes and film series right.** The second season of a remake no longer turns into the old show, and films listed as "Part II: …" are found. Gemini is also told to go through every kind of title, so fewer films and OVAs are forgotten.
  - For Rurouni Kenshin this fixes season 2 of the 2023 show and the first two live-action films. Titles that were "not found" before are looked up again by themselves.
  - A saga that was saved with the wrong season stays the way it is: take that season out and add it again, or make the saga again.
- **Anime search combines more.** Brand-new seasons, recaps and bonus episodes now go with their show too: for Rurouni Kenshin that is the third season of the remake, New Kyoto Arc and the specials.
  - The anime list doesn't link these to a show yet, so the app works it out from their names in the list. That was right for 99% of the seasons and 95% of the extras it was tried on. Standalone spin-offs keep their own poster.
