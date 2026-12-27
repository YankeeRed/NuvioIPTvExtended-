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
- **Years in anime search.** The list behind a combined anime shows the year next to every name, so an old show and its remake are easy to tell apart.
  - Most anime add-ons leave the year out of their search results. The app gets it from the details of each title when you open the list, so it can appear a moment later.
- **Gemini puts films in the middle of a series.** Gemini is told more clearly to look between which episodes a film belongs, and "Fill in with Gemini" now splits a series that is already in your saga.
  - The split goes in the story order. If your saga had no such order it is added, and your own order stays the way it is. Episode numbers you typed yourself aren't changed.
- **Sagas find more OVAs and specials.** Titles like "Black Clover: Jump Festa 2016 Special" were "not found", because anime add-ons list them as a small series instead of a film.
  - They are looked up again by themselves, also in sagas you already saved. They count as watched once all their episodes are.
- **Tidier list of specials in anime search.** Tap an anime that was combined and its OVAs and specials are under one heading, by their own names. The ones with a story of their own come first, recaps and other small extras last.
  - Which ones are small is worked out from words in the name, like "recap", "special" or "ending", so now and then one can be in the wrong half.
