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
- **Smoother on TV boxes and smaller phones.** Moving around with the remote reacts faster, rows scroll lighter, and the newer pages open quicker after an update. Nothing was removed.
  - Every press of an arrow measured everything on the page several times; now it only looks up what the remote is on. On a TV box, and on a phone with less than 4 GB of memory, pictures appear at once instead of fading in and the out-of-focus pictures behind tickets are a tiny copy instead of a live blur. Phones with more memory look the same as before. The list Android prepares in advance after installing now has the new Home, details, Live TV, Library, Music and TV pages.
- **Every title is in your library once.** A show or movie you added from different places, such as an anime list, AIOStreams and Nuvio, is now one entry with one watch history. What you watched under either of them counts, it is once in Continue Watching, and removing it removes it everywhere.
  - Titles are the same when they share an IMDb or TMDB id, or have the same name, kind and first year. The public anime list links Kitsu, MyAnimeList, AniList and AniDB entries to their show. Later seasons and second halves that an anime list keeps as titles of their own stay separate, because their episode numbers start over.
  - Nothing is deleted: both entries stay stored and are only shown as one. To see them apart again, turn off Settings › Tracking › One entry per title. Applies to the library and history kept by Nuvio, not to lists kept by Trakt, Simkl or MDBList.
- **Downloads from add-ons and TorBox go to your folder too.** Pick one in Settings › Downloads › Movies & TV and every new download ends up there, where a file manager can see it. They stay on the phone even if you remove the app.
  - A download is made inside the app first and moved once it is complete, so it needs room for the file twice for a moment. If the folder is full or its drive is not connected, the download stays inside the app and still plays. Subtitles stay inside the app. What you downloaded before is not moved. Both players can play from the folder.
- **The folder button on Downloads works.** It opens the folder you picked. If you picked none, it says where your downloads are.
  - It used to open the app's own private folder, which no file manager can show. Downloads from add-ons and debrid still stay inside the app, and it tells you so.
- **A long folder name no longer squeezes the text beside it.** In Settings › Downloads it now goes on over two lines.
- **Your playback settings stay.** Auto play, your preferred languages and the other player settings no longer go back to what they were after an update or a restart.
  - At every start the app took the server's copy, even when yours was newer and had never got there. Now only what changed on another device comes in, and what you changed is sent. A device that never had a setting no longer removes it for the others, and losing the sign-in no longer clears them.
- **The remote's frame is checked on every page.** Panels over a Live TV channel and the menu over a poster now keep the remote inside until you close them, and the empty space around the player's panels is no longer a stop.
  - An automatic test wanders through the pages with the remote and compares the frame with what the remote is really on.
- **A first page for new installs.** Starfish now starts with a choice: "Restore my backup", "I'm new here", and on a TV also "Copy from my phone". Devices you already use don't get it.
  - After it comes Settings › System › Set up the app: account, add-ons, TorBox, Gemini, tracking, YouTube, music accounts, Live TV and backup, each with a check mark once it is connected. You can open that page any time. Restore takes the newest backup on your server, or a file.
- **Your sign-ins are in the backup.** YouTube, YouTube Music, Spotify, Trakt, Simkl, AniList, MDBList, Last.fm, Google Drive and your own music servers come back with a restore. Only with a backup password: turn on "Include sign-ins, API keys, Live TV and VPN" in Settings › System › Backup.
  - Restoring never replaces an account that is already signed in on that device, and it lists which ones came back. A service can still ask you to sign in again, and some may sign the old device out. The sign-in to your own server is not saved.
- **Copy your setup from the phone to the TV.** On the phone, open Phone and TV, connect, and tap "Copy them" to send your keys and sign-ins over. They go in once a profile is open on the TV.
  - It goes straight from phone to TV over the encrypted link and only adds what is missing there.
- **Spotify stays signed in.** You no longer have to sign in to Spotify again after closing the app.
  - The sign-in is kept encrypted on the device and gets a new key by itself. Signing out deletes it.
- **Your server can be built into the app.** When it is, a new device only asks for a code instead of the address.
  - The address is locked inside the app with that code, and the build takes both from the repository secrets HOME_SERVER_URL and HOME_SERVER_CODE (at least 12 letters). Without them the button isn't there.


