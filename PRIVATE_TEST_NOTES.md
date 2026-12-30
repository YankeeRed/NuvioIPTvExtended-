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
- **Missing YouTube songs.** Music now reads all of your liked songs from YouTube, and songs that are only in your YouTube playlists count in Library too.
  - When YouTube failed to send one page of your likes, the app took that for the end of the list and saved the shorter version. It now asks again up to three times, keeps the songs it knew before, and says so in Library when YouTube stopped partway.
  - The songs of your playlists are read slowly in the background, once a day per playlist. Watch later, liked videos and mixes are left out, and from lists that are mostly other videos only the music is taken.
  - The number can still be lower than on YouTube: a song and its music video count once, and videos that were removed are not sent.
- **Import from Spotify.** Bring your Spotify playlists over in Music: the songs are found on YouTube Music and played from there, without ads. The button is in Library.
  - Without Premium: export your playlists at exportify.app and pick the file. TuneMyMusic files, the ZIP from Spotify's own data download and pasted "Artist - Title" lines work too.
  - Signing in to Spotify in the app also works, but Spotify only allows it with Premium and a Client ID of your own; the page explains the steps.
  - About one song a second is looked up. Songs the app isn't sure about are listed so you can pick the right one, and an import that was interrupted goes on later. It is a copy: import a playlist again to add its new songs.
- **Podcasts.** Search for podcasts and episodes in Music, follow the ones you like, and listen or watch: Sound and Video are one tap apart.
  - Each episode remembers where you stopped, as sound and as video. The player has back 10 and forward 30 seconds and a speed only for podcasts.
  - Library has a Podcasts page with what you started and the podcasts you follow. Episodes don't count in your music stats or suggestions.
