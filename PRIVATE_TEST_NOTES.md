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
- **Sagas: Fill in with Gemini puts titles in the right place.** New OVAs landed at the top of the story order, and the movie was listed twice. Both are fixed.
  - It went wrong when a show was split by episodes in your list and by seasons in the new answer. A list that is already mixed up has to be made again.
- **Sagas: OVAs with the same name are told apart.** The KonoSuba OVAs of 2025 opened the ones from 2016 and 2017. Now each opens the right one, also in sagas you already made.
  - Your add-on gives them the same names, and the app took the first one. It now goes by the year as well.
- **Sagas: the app waits when Gemini is busy.** Instead of giving up after a few seconds, it tries again for about a minute. It also knows the main show's OVAs when you start from a spin-off.
  - It asks both models again after 20 and after 40 seconds, but only when Google says that they are too busy.
  - A film that a show also lists among its specials now opens the film's own page, in new sagas.
