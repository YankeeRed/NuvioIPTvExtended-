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
- **Create your own saga with Gemini.** The first card in the Sagas row makes a line for any franchise you name. Google's AI lists its films and shows in release and story order, you check the list, and it then works like every other saga.
  - It needs your own Gemini key. The app has a button that opens Google's page for it, and you paste the key once. It is stored encrypted on this device and never synced.
  - Only the name and wishes you type are sent to Google, not what you watch.
  - Every title is looked up in your add-ons or TMDB, and the ones not found are marked, so you can take out anything the AI made up. You can also add, move and remove titles, or build a whole list by hand without a key.
  - To pick up new releases, tap the pencil on your saga, then Fill in with Gemini. It only adds what is missing: your own order stays, and titles you took out don't come back.
  - AI can get an order wrong or not know very new releases yet. Your own sagas belong to the profile they were made in and aren't synced to other devices.
- **Sagas: big franchises as a train line.** Home has a new row, Sagas, with 41 franchises: Marvel, Star Wars, James Bond, Harry Potter, Dragon Ball, Demon Slayer, Fate and more. Each one is a line with its own colour, and every film or show is a stop. Open one to see which stops you've done, where you are, and the next stop with Play and Details.
  - Most sagas can be watched in release or story order (Marvel, Star Wars and Star Trek also films only). Your choice is remembered on this device.
  - What you already watched counts. Films are recognised by name and year straight away; shows count once you have opened the saga, because their episodes have to be looked up first.
  - Titles are looked up in your own add-ons with search, then TMDB, the first time you open a saga. A title that isn't found or isn't out yet doesn't count towards the total, and is tried again after three days.
  - Sagas you're in the middle of come first in the row. To hide the row: Settings › Home screen › Sagas on Home.
  - The lists are written into the app, so a brand new film shows up after an app update.
