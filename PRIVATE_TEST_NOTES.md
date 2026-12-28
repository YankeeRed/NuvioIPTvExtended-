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
- **Sagas: movies and spin-offs come from your add-ons, too.** Before it asks Gemini, the app now looks up every movie and show with that name, so they're less likely to be missed.
  - Gemini decides which of them belong, because something else can have the same name. Related titles with quite different names still depend on what Gemini knows. You can add those with Add a title.
- **Sagas: seasons and OVAs are in the right order again.** For KonoSuba, each season is listed once, and the two OVAs from 2025 come after season 3.
  - Gemini sometimes lists seasons as separate shows, like KonoSuba from 2016 and KonoSuba from 2017. The app now recognizes them by the years your add-on gives. A real remake stays a show of its own.
  - A short name like "konosuba" now finds every show of the series, so Gemini is told about their seasons and OVAs. Before, the app could pick a spin-off and tell Gemini nothing about the main show.
  - In the release order, an OVA the app adds goes behind everything that came out before it.
