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
- **Downloads look better: posters in place of a list.** Your films and shows are now posters, three in a row, with a mark for watched and locked. A show has a page with its picture, a normal-sized name and a button that plays the next episode.
  - The button goes on with an episode you began, or else plays the first one you haven't watched. Hold a film's poster, or tap its dots, for its options. Episode names get two lines, and the bar shows how much of a show you have watched.
  - A long name used to fill half the page, because it was written in the size of a page title.
- **Artist pages look new, with albums first.** An artist now has a big picture, their newest release, their albums and singles as covers, their most popular songs and a text about them. Tap an album to see its songs.
  - "All songs" opens the full list, and "Show all" opens a whole row. There are also Shuffle, Mix, the songs you like by them, videos and similar artists. Listener numbers and the text come from YouTube Music, for the artists it has them for.
  - Back from an album now returns to the artist, at the place where you were. An artist page needs one request to YouTube Music in place of up to a dozen.
- **Album and playlist pages look better, too.** They have a large cover with its colours behind it, a Shuffle button and the description. The Play button is readable again.
  - The text on the Play button was always white, also on themes with a white button.
- **Sagas: every OVA is in the story order, too.** Gemini sometimes puts an OVA only in the release order. The app now adds it to the other orders as well, at the time it came out.
  - This works for OVAs your add-ons list as specials of the show. Run "Create your own" again for a saga you already made.
- **Fixed: "YouTube Music is temporarily limiting requests".** The last update asked YouTube about each of your liked songs separately, which was too much at once. Albums now fill in much faster and with far fewer requests.
  - 50 songs now go into one request, so 500 liked songs take about 10 requests in place of 500. Followed channels are looked up one every 10 seconds, at most 20 an hour, and not at all when you already have songs by them.
  - When YouTube Music still says no, these lookups stop for 6 hours, so search and playback aren't held up by them. Gemini's songs are looked up one by one, too.
