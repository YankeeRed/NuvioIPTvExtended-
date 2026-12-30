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
- **Music stops playing the same list over and over.** Up next now leaves out songs you just heard and adds new ones before the list runs out.
  - Tapping a song in a Home row used to queue that row as it was, every time. Songs you heard or skipped in the last 12 hours are now left out of what follows. Rows made of songs you already heard, like Recently played, keep them, with the longest ago first.
  - Pressing Next on the last song used to start the same list again. With Autoplay on, it now goes on with new songs.
  - With three songs left, Autoplay adds up to 25 more, based on the last song, another song from the list and one you enjoyed before. It never adds more than three by one artist at a time, and it knows that a song and its music video are the same.
  - Albums and playlists still play complete and in order. If Repeat all is on, Up next now says so and lets you turn it off there.
- **See how much data the app uses.** Settings has a new Data usage page. It shows how much went to downloads, videos, music and YouTube, each split into Wi-Fi and mobile data, for today, 7 days, this month, last month or all time.
  - Bars show each day of the week or month; tap one to see that day. Start counting again sets everything back to zero.
  - Downloads are everything saved to the phone, songs, YouTube videos and recordings too. Videos are movies, shows, trailers, torrents and Live TV. Music videos played in Music count as Music.
  - Each player and download counts the data it really loads, so a song or part of a video already kept on the phone adds nothing. With the MPV player it is worked out from its measured speed, so it can be slightly off.
  - Everything else is what Android counted for the app on top of that: posters, searches, uploads, updates, and videos from Usenet providers set up in the app. Android can be a few minutes behind.
  - Counting starts with this update. The numbers are for the whole phone, not per profile, stay on the phone, and never say what you watched. Casting and other player apps are not counted.
