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
- **Subtitles start in your language.** A new episode no longer starts with Chinese or another language when your preferred language is English.
  - Sources that bring their own subtitles had each of them switched on in turn, so the last one stayed. They are now only added to the list. If the player still puts one on in a language you didn't choose, the app picks again by your settings. One you pick by hand stays. With "Use Forced Subtitles" on and English audio, only subtitles for signs and foreign lines show, or none.
- **Smoother and quicker, most of all on TV boxes.** The app opens with about half the work and the first scroll is much lighter, right after an update too. Nothing was removed.
  - An update now tells Android which parts to prepare while it installs. Until now an updated app ran unprepared until Android got to it by itself, often days later. This works for updates made from this version on, so you notice it with the next one. Android shows a short question, the app closes, and you open it again from a notification or the home screen.
  - The remote looks up what it is on once per press. On a TV box, and on a phone with less than 4 GB of memory, pictures appear at once instead of fading in and the out-of-focus pictures behind tickets are a tiny copy instead of a live blur. Phones with more memory look the same as before.
- **Every title is in your library once.** A show or movie you added from different places, such as an anime list, AIOStreams and Nuvio, is now one entry with one watch history. What you watched under either of them counts, it is once in Continue Watching, and removing it removes it everywhere.
  - Titles are the same when they share an IMDb or TMDB id, or have the same name, kind and first year. The public anime list links Kitsu, MyAnimeList, AniList and AniDB entries to their show. Later seasons and second halves that an anime list keeps as titles of their own stay separate, because their episode numbers start over.
  - Nothing is deleted: both entries stay stored and are only shown as one. To see them apart again, turn off Settings › Tracking › One entry per title. Applies to the library and history kept by Nuvio, not to lists kept by Trakt, Simkl or MDBList.
- **Downloads from add-ons and TorBox go to your folder too.** Pick one in Settings › Downloads › Movies & TV and every new download ends up there, where a file manager can see it. They stay on the phone even if you remove the app.
  - A download is made inside the app first and moved once it is complete, so it needs room for the file twice for a moment. If the folder is full or its drive is not connected, the download stays inside the app and still plays. Subtitles stay inside the app. What you downloaded before is not moved. Both players can play from the folder.


