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
- **A nicer top for a saga's page.** Instead of the name in huge letters you see the posters fanned out over the artwork, with the logo and your progress below. Tap a poster to open that title.
  - The poster in the middle is your next stop, up to five titles are shown. The name comes back in the bar at the top, on one line, when you scroll down. The logo is the one your add-on or TMDB has for the title.
- **An anime shows up once in search, not once per season.** The seasons are combined under the poster of season one, with "3 seasons" below it. Tap it to pick the season you want.
  - Works for the anime rows in both "Movies & series" and "Search all". Specials are at the end of the list. When the search doesn't find season one, the earliest season it did find is on the poster.
  - Which seasons belong together comes from a public anime list (about 1.3 MB, fetched at most once a week when you search for anime). It also knows seasons with their own names, and keeps a remake apart from the old show. Titles it doesn't know are combined by name.
  - Holding a combined poster opens the seasons too. The watched tick shows once every season found is watched.
- **An add-on's error no longer replaces a show's page.** Opening a title could show a page called "Flix-Streams" with "404 - Not Found". The app now skips such an answer and takes the details from your next add-on, or from TMDB.
  - Some add-ons send their error in the shape of a title, so the app took it for the real details. If nobody else knows the title, you get the normal "couldn't load" message.
