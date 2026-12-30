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
- **Your YouTube account now fills your music library.** Library › Artists and Albums are built from all your liked songs, not only the ones you liked in this app. Artists you follow on YouTube are there too. Tap an artist to see your own songs by them, with a button to everything they made.
  - YouTube sends liked songs with only the artist's name. The app needed a link to the artist's page to list them, which is why just one showed up. Albums are looked up song by song, so they fill in over several minutes while Music is open. A song that came out as a single doesn't count as an album.
  - YouTube doesn't say which of your subscriptions are artists. The app looks each one up once in YouTube Music, so now and then a YouTuber who also makes music may show up.
- **Music Home knows your taste better.** Mixes, quick picks and "Because you listened to" now also use your liked songs, the artists you follow and what you played on YouTube.
  - They only used what you played, liked or saved in this app before. The watch history is read again every few hours, only songs are taken from it, and it stays on this phone.
- **New: Picked by Gemini.** A row with songs Gemini thinks you'll like, once a day, with a New picks button. It starts switched off: turn it on in Music › ⚙ › Home rows.
  - It uses the Gemini key you added for your sagas. While it's on, the names of up to 30 artists and 40 songs go to Google. Only songs that are found in YouTube Music under that name and artist are shown.
- **"Because you listened to" is no longer said twice.**
- **New: Add-on usefulness.** See which add-ons inside AIOStreams are worth keeping and which are only clutter. It's in Settings › Content & Discovery. Each add-on gets Keep, Extra or Turn off, with the reason. It is only advice and changes nothing by itself.
  - It counts AIOStreams' own statistics, so Statistic Streams has to be on there (Results › Also in the list). An add-on gets advice after 5 movies or episodes, or as soon as you pick one of its sources.
  - It also checks if the sources are right: openings and trailers, another episode, an episode in place of a movie, or a movie from another year count as wrong. When the name leaves room for doubt, such as other numbering in anime, it says "Doubtful". Tap an add-on to see the files.
  - AIOStreams keeps one copy of a file that several add-ons find, so "Extra" can still be a decent add-on. The last 60 searches of each profile are kept on this device only, and nothing is kept during private viewing.
- **AIOStreams statistics show up where they belong.** They now stay at the top or bottom of the source list, as you set in AIOStreams, also with filters on.
  - "Season packs first" used to move season packs without a stated quality to the very top, above the statistics. Errors from AIOStreams are kept in view the same way. They are never played or downloaded.
