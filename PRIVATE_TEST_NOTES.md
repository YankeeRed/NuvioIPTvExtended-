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
- **One Stats page in Library.** Insights and Curio's Watch stats are now one page with four parts: Overview, Taste, Shows and films, and History. The chart button in Library opens it, and so does Watch stats in Curio.
  - Overview has your level over the covers you watched last, watch time with bars you can tap, the change from the days before, days in a row, longest sitting, biggest day, your five most watched titles and the hours you watch at. Pick 7 days, 30 days or all time.
  - 7 and 30 days are timed by the player on this phone. All time is an estimate from the length of everything marked watched. The bars show months once more than 30 days are kept.
- **Upcoming on Home shows today's releases.** An episode that comes out today stays in the row for the whole day, marked "Out today", until you watch it.
  - The row dropped an episode the minute it aired. One with only a date and no time was gone from midnight on, while the Calendar still listed it.
- **New music player.** The song page has a large cover, a page in the cover's own colour, bigger buttons with their names, and a line you can drag. Held sideways, everything fits next to the cover.
  - Swipe the cover left or right for another song, or down to close. Artist, album, share, sound quality and settings are under the three dots.
  - The music video page has the same look. Upright, the queue or the words are below the video; sideways, the video fills the screen. Tap to show or hide the buttons, and double tap a side to jump 10 seconds.
  - Lyrics are one size, move smoothly, and wait a few seconds when you scroll by yourself. Tap a line to hear it. The app's menu bar no longer covers the video.
- **Songs play as songs, not as music videos.** When a row only has the music video, the app now plays the real song: the album recording, without the video's intro. The video is one tap away with the Song / Video switch.
  - It uses YouTube Music's own pairing of song and video, or a careful search by title, artist and version. When nothing fits for certain, the video's sound plays as before.
  - Finding the song can take a few seconds the first time. You can turn this off in Music settings: "Play the song instead of its music video".
- **Lyrics keep time, also with a music video.** The words are now moved to where the video really sings them. If a song is still early or late, set it with − and + below the lyrics; the app remembers it for that song.
  - Lyrics are written for the album version, so a video with an intro was off from the start. The app uses YouTube Music's own comparison of the two, or else compares the words with the video's captions. When neither exists it tells you, and you can set it by hand.
- **More lyrics are found.** The app asks with a clean title and artist and waits longer for slow lyrics sites. When nothing is found there's a Try again button.
  - Songs opened from Home were looked up as "Asking Alexandria • 42M views". Words without timing are now shown too, instead of nothing.
- **Your YouTube likes count everywhere.** A song you liked on YouTube Music has a filled heart in the player and in song menus, so you don't have to like it again. A song and its music video show up once in Liked songs.
  - Tapping the heart also changes it on YouTube, including from the small player bar, where that didn't work before. A live version or a remix keeps its own heart.
- **Your listening: your own Last.fm-like page.** In Music › Library, see how long you listened, your top artists, songs and albums, and every play with its time. Pick 7 days, 30 days, a year or all time.
  - It stays on this phone and needs no account. A play counts after 30 seconds, or half of a short song. Listening time starts with this update; older plays are counted without time under All time.
  - Sending plays to a real Last.fm account is still possible in Music settings, with your own key.
- **Better music picks from how you listen.** Quick picks, Daily Mixes and Discover Weekly now look at how long you listened, not only at what you started. A song you keep skipping is left out.
  - A song heard to the end counts fully, half a song counts half, and skipping within 30 seconds counts against it. After two skips the song is no longer picked, until you play it yourself. Everything fades over about three weeks.
- **Subtitles no longer start in a random language.** Your subtitle choice for a show is now found again by its language and name. If you pick English "Signs & Songs" in one episode, the next one starts with it too, or follows your preferred language when it isn't there.
  - The app used to go by the track's number in the file. Another release has its tracks in another order, so the same number could be Vietnamese.
  - If you picked full subtitles, a track with only signs and songs is now used only when there is nothing else in that language.
