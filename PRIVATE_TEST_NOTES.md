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
- **Subtitles no longer start in a random language.** Your subtitle choice for a show is now found again by its language and name. If you pick English "Signs & Songs" in one episode, the next one starts with it too, or follows your preferred language when it isn't there.
  - The app used to go by the track's number in the file. Another release has its tracks in another order, so the same number could be Vietnamese.
  - If you picked full subtitles, a track with only signs and songs is now used only when there is nothing else in that language.
- **Many more files in Library › Cloud find their title by themselves.** Anime saved under a Japanese, Chinese or Russian name now gets its poster and name too, and so do files that carry the English name in brackets. Everything that wasn't found before is looked up again once.
  - The app now tries every name in a file: the one in brackets, the Japanese, Chinese and Latin parts apart, and Russian names in Latin letters. For anime that is still unknown, it asks AniList what the title is called in English. That needs no account, but AniList is sent the name.
  - AniList only allows about thirty questions a minute, so the hardest files come last and can take a few minutes. A title is only used when a name really fits, so some files stay unknown.
  - "Show II - 11" and the Chinese for "season 2" now count as season 2, once the show is known.
- **Picking a title yourself is easier.** The window in Library › Cloud now shows the likeliest titles first and lists every name in the file to search with one tap. There's also a button to clear the search, and Match automatically really looks again.
- **OVAs are no longer saved as "episode 11".** Many releases count the OVA after a season of ten as its episode 11. Library › Cloud and Downloads now put it under Specials, with its own name and picture. Ones you already downloaded move when you open the show in Downloads.
  - The app only does this when it's sure: as many OVAs came out between that season and the next as there are episodes too many. Nothing is downloaded again.
  - Specials come after the seasons, so Play on a show's page starts with the real first episode.
- **You can change which episode a file is.** In Downloads, tap the dots next to an episode, then Change episode. In Library › Cloud, tap the pencil, or hold any episode. Then pick the right one from the show's list.
  - Cloud remembers your choice on this phone, for watched marks, sources and season downloads too, and has Undo change. Files under "Other files" can be given an episode the same way.
- **Every artist in Music › Library opens the new page.** Tapping an artist you don't follow used to show only a plain list of your songs. Now you get the artist's picture, albums, singles and story, just as for the ones you follow.
  - Your own songs are one tap away: "24 songs by … in your library" on the artist's page opens the list, and its play button plays them. It counts liked songs, downloads and your own playlists.
  - The page opens at once with a loading sign. When it can't be loaded, or YouTube Music has none, your songs are still there.
- **Downloads: the size below a poster is no longer cut off.** A round corner took a bit of the first digit.
