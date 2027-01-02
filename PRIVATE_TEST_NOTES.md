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
- **The remote no longer ends up on old pages.** On the TV, the frame in Music sat beside the buttons: it was on the page behind the one you saw. Pages behind another one are now out of the remote's reach.
  - Covers Music and Free-Tube opened from the menu, and lyrics, queue and info over Now Playing. A panel that opens takes the remote to its first button and keeps it until you press Back.
- **The orange frame follows the remote on the "Who's watching" page.** On the TV the frame stayed on the first profile while you were already on another one.
  - The frame was only redrawn when the page itself changed. Now every press of the remote moves it, on all pages.
- **No more code that can't work on the sign-in page.** With your own server, the page offered a code for nuvio.tv/link. That website only knows Nuvio's own accounts, so it always said the code was invalid. Use Set up with my phone instead.
  - With your own server the nuvio.tv button and the link sign-in are gone; with Nuvio's own server they stay as they were.
- **Play on TV.** A TV button in the player, on movie, show and anime pages, in the menu of an episode and in the menu of a Live TV channel starts the video in Starfish on your TV. From the player it goes on at the same second with the same source, sound and subtitles, and the phone stops.
  - Starfish must be open on the TV with a profile picked, and both must be on the same Wi-Fi. The first time you type a code the TV shows.
  - From a title's page the TV looks for the source itself, by its own player settings. Live TV uses the TV's own channel when it has it.
  - Videos saved on the phone, and special links of some portal providers, can't go to the TV. Torrents need torrent playing to be allowed on the TV; otherwise it looks for another source.
- **Your phone is the TV's remote and keyboard.** Settings › System › Phone and TV › Open the remote gives you arrows, OK, Back, pause, skip and volume. When the TV is on a text box, type it on the phone.
  - While the TV plays, a small TV tab stays at the right edge of the app to open the remote again.
  - What the two say to each other is encrypted, and only paired phones get in. On the TV you can forget a phone again.
  - If a VPN app keeps the TV out of the list, type the address that the TV shows under its code.
  - Volume only works on TVs and boxes that let apps change it.
- **Set up with my phone: no more typing your server address on the TV.** The TV's sign-in page has a new button that shows a code. Type it in Starfish on your phone, tap Sign it in, and the TV goes to your server and your account.
  - The same works for a new phone: press Set up with my other phone on it, and use Set up another device on the one that is signed in.
  - If your server doesn't allow signing in this way, only the address is filled in and you can type the rest from the phone.


