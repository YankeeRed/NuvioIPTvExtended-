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
- **Sagas find films that are split into parts.** "Infinity Castle Part 1" was "not found", because add-ons call it just "Infinity Castle". It is found now, also in sagas you already saved.
  - Only the first part is matched without its number, and only in the same year, so a second part isn't mixed up with it.
- **Sagas get remakes and film series right.** The second season of a remake no longer turns into the old show, and films listed as "Part II: …" are found. Gemini is also told to go through every kind of title, so fewer films and OVAs are forgotten.
  - For Rurouni Kenshin this fixes season 2 of the 2023 show and the first two live-action films. Titles that were "not found" before are looked up again by themselves.
  - A saga that was saved with the wrong season stays the way it is: take that season out and add it again, or make the saga again.
- **Anime search combines more.** Brand-new seasons, recaps and bonus episodes now go with their show too: for Rurouni Kenshin that is the third season of the remake, New Kyoto Arc and the specials.
  - The anime list doesn't link these to a show yet, so the app works it out from their names in the list. That was right for 99% of the seasons and 95% of the extras it was tried on. Standalone spin-offs keep their own poster.
