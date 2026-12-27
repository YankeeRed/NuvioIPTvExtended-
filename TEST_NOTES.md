# Test build notes

<!--
Public Beta notes: what's changed on dev since the last public Beta (Release Beta to Users, once Stable/Beta
is in). Every change gets the same line here AND in PRIVATE_TEST_NOTES.md. When the "What changed"
box is left empty, the Beta uses this list (headings with nothing under them are left out) and then
removes the lines it used. Lines that went out in a Stable release (Release Stable to Users) are removed
too. Typing in the box uses the box instead and leaves this file alone.
-->

## Live TV
- Move several channels or groups at once (Discord #233): in Manage, long-press to select more than one, then drag any of them to move them all. Back clears the selection. To test: a few favorites that aren't next to each other, groups, and dragging the same one twice in a row.
- Stream format is now set for each Xtream playlist: tap the playlist, then Stream format. Changing it for all of them in Settings › Live TV asks first, so it no longer replaces the formats you picked on your TV without warning.
- A failed update no longer replaces your saved channel list with a broken one (bArKEr).
- If a different account signs in on this phone, the app asks before syncing instead of mixing the two setups. Please try it if two people share a device.

## Recordings


## Faster and lighter


## Sports
- Pick Your Teams lists every league, including the ones without teams: Boxing, UFC, Formula 1, MotoGP, Darts, Snooker, WWE and more (Discord #254, #256). Pressing and holding a league in Edit League List can now follow it. To test: follow and unfollow Boxing from both places, and search for a team.
- Fixed: the Sports settings button closed the app in English and French, and so did the Sports list in Profiles & Sync › Choices for each setting. Please open both.

## Other
- **Season 3 of KonoSuba is really found now.** Gemini also writes later seasons as just a number, like "KonoSuba 3" or "Overlord II". Those are now recognised as seasons too.
  - The previous update only knew "S3" and "Season 3". A number only counts as a season when the same show is in the list without it, so "Mob Psycho 100" stays as it is.
  - Lists you saved earlier are fixed when you open the app.
- **Find season pack.** On a show's "Choose episodes to download" page there is now a Find season pack button under the seasons. It looks for the whole season as one download, even when TorBox doesn't have it yet, and lists what it finds with size and quality. Pick one, and "Add and download" saves the season to your phone by itself once TorBox has it.
  - It searches your add-ons and, if you set up Prowlarr or Jackett, your torrent sites. Packs marked "Ready in TorBox" are there at once; the others can take TorBox minutes to hours.
  - "Add to TorBox" only puts the pack in your cloud, without saving it to the phone.
  - Episodes you already have in Downloads are skipped. The download comes from TorBox, not from other people's phones or computers, and follows your Wi-Fi and mobile data choice.
  - With the app closed, TorBox is asked about every 15 minutes. A pack that names no season is only offered for season 1, and an add-on's pack can only be listed when the add-on says which torrent it is.
- **Creating a saga goes on in the background.** You can use another app or page while Gemini works, then come back to the finished list.
  - Leaving the app used to cut the connection, which showed as a Gemini error. The app now asks Android to let it finish, and asks Gemini again by itself if the connection was cut anyway.
  - If Android closes the app completely, the search still has to be started again.
- **Later seasons are found in sagas.** A season Gemini wrote into the title, like "KonoSuba S3", is now recognised as season 3 of that show.
  - The app was looking for a show called exactly that, so it said "Not found". Sagas you already saved are fixed too, as long as the show itself is in the list.
  - A show with later seasons further down now says which seasons it stands for, like "Seasons 1–2". That makes the order readable: seasons 1 and 2, the film, the spin-off, then season 3.
  - Gemini is also told to put prequels first in story order, and never to write a season into a title.
- **Choose which sagas are on Home.** Hold down a saga and tap Take off Home, or tap Choose sagas at the start of the row to check only the ones you want.
  - Uncheck all clears the row in one go. The list is also in the Home settings, below Sagas on Home, and each profile has its own choice.
  - Nothing is deleted: check a saga again to bring it back. Your own sagas can be taken off the same way.
- **Curio: what to watch next.** A new page under More picks films, shows and anime you will probably like, from what you watched and how you rated it. Choose a mood like Cozy or Mind-bending, or see only anime.
  - It needs a free TMDB API key. The page asks for it the first time, shows where to get one, and checks it. The first round takes a few minutes and several hundred requests to TMDB, so Wi-Fi is best. After that the picks are renewed daily, and after you watch or rate something, while the app is open and nothing is playing.
  - The picking happens on your phone with fixed rules, no AI service. TMDB is asked about single titles; your history isn't sent as a list. Anything watched with Private Viewing on is not used.
  - Tap ⋮ on a pick to rate it or see why it was picked. If Trakt is connected, its recommendations are used too.
  - You can move Curio into the menu bar in Settings › Menu & Features. The engine comes from Nuvio One by zoga2o3-ops and contributors.
- **Roll the dice.** Can't decide? Answer up to five quick questions on the Curio page (or none) and get one random pick that still fits your taste.
  - Only well-rated titles you haven't watched can come up, and nothing comes up twice while the app stays open.
- **How was it?** After a film or the last episode of a season, Curio asks if you loved it, liked it, or it wasn't for you. Your answers steer the picks.
  - It starts once you have opened Curio, comes after you leave the player, and asks once per film or season. You can switch it off in Curio's settings (⚙).
  - You can also hold any poster and choose Rate for Curio. "Not for me" keeps a title out of Curio for good, until you remove the rating in Curio's settings.
  - Using your Trakt ratings, or sending yours to Trakt, are two separate switches there. Both are off.
- **Curio rows on Home.** Show your favorite moods as rows on Home, like Funny movies or Anime. They are off until you pick some in Curio's settings (⚙).
  - A row shows up to 15 titles. A row with nothing in it stays hidden.
- **Clearer names in sagas.** Long names now start with the part that differs, like "Season 3" or "Legend of Crimson", so the rows of a saga no longer look the same.
  - Only names too long for the list are changed. Tap a title in a saga to see its full name.
  - Later seasons no longer show the year the show began.
- **Create with Gemini gives up less easily.** If Gemini's first model is too slow, the app now tries another one. If it still fails, it shows what went wrong.
  - It used to stop at the first connection problem and always say that Gemini couldn't be reached.
  - Invisible characters that came along when copying the key are removed. They could make every request fail.
- **Suggestions when you create a saga.** Type a name and matching films and shows appear with their posters. Tap one to fill in its full name.
  - They come from your add-ons, or TMDB when those find nothing. You can ignore them: a franchise name that is no title itself works too.
- **Gemini key check.** When you save a Gemini key, the app asks Google right away if it works, and tells you.
  - A key Google refuses isn't saved. If Google can't be reached, the key is saved and the app says it couldn't be checked.
  - The check only asks for Google's list of models. Nothing about you or your sagas is sent.
- **Private Viewing.** A switch in Settings > Tracking. While it is on, nothing you play is saved: no progress, no Continue Watching, no watched marks, no history, and trackers aren't told.
  - It is off at first, for one profile on one device, and stays on until you turn it off. A short message reminds you each time you start a video.
  - Because episodes aren't marked as watched, Remove after watching and Smart downloads don't react to them either.
  - Live TV's own list of recent channels is not covered.
- **AniList.** Connect it in Settings > Tracking and each anime episode you finish moves the show forward on your AniList.
  - It needs your own app entry on AniList, once. The card explains how. No new build is needed for it.
  - AniList keeps every season, and often half of one, apart. The app finds the right one by the day an episode aired. If that isn't clear, it changes nothing and says so on the card.
  - It only goes one way and only forward. Finished titles on your list are left alone, and episodes you mark as watched by hand are not sent.
- **Trakt can be connected.** Connect Trakt in Settings > Tracking works now. With it come Trakt's own recommendations, ratings and reviews on film and show pages.
  - Earlier builds had no Trakt app ID in them, so the button was greyed out. Simkl and MDBList still have none.
  - Everyone signs in with their own Trakt account. The app ID gives nobody access to another person's account.
- **Sagas with posters and logos.** The cards in the Sagas row now show posters, starting with your next stop, and the franchise's logo where there is one. The logo is also at the top of a saga's page.
  - Posters come from your add-ons or TMDB and appear as you scroll to a card. After that they are remembered.
  - There is no single logo for some franchises, like Marvel or James Bond. Those keep their sign and name.
- **More Like This without an account.** Films and shows now get recommendations at the bottom even if you have no Trakt account. A saga's page ends with them too.
  - Until now the row needed Trakt, Simkl or TMDB (which is off at first). Without them, it now shows titles from your add-ons' catalogs that share the most genres and come from around the same time.
  - Trakt, Simkl or TMDB recommendations are still used when they are set up, and are a closer match. If Trakt or Simkl has nothing for a title, the next source is tried.
  - It needs an add-on with catalogs sorted by genre, like Cinemeta.
  - For a saga, recommendations for titles from its beginning, middle and end are mixed, without the titles of the saga itself.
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
- **Episodes left is right again.** The number in Continue Watching now includes the episode on the card, so a show with one new episode says 1 EP left instead of 0.
  - It used to count only the episodes after the one on the card. The episode list is now also read again every 6 hours, so new episodes show up when the app stays open for days.
- **New episodes are easier to notice.** A card you've just started keeps saying New for a week, and new-episode alerts no longer get lost.
  - Android can run an alert hours late, and opening Nuvio before that cancelled it. Now it's shown when you open the app, up to a day late, unless you already started the episode. Alerts come at 9:00, or when the episode comes out if that's later. They need Settings › Notifications to be on.
- **Remove after watching works for every download.** Settings › Downloads › Remove after watching has a new choice, All downloads, so episodes and movies you downloaded yourself are deleted too once you've watched them. Anything you lock stays.
  - Before, it only removed episodes that Smart downloads had saved, and only while Home was open. Now it runs on every page, about 2 seconds after the video and the floating player are closed, and a message says what was removed. It also works with Smart downloads off.
  - If you had it on, it stays on Only Smart downloads until you pick All downloads. If that would delete something right away, you're asked first. Something you watched before downloading it stays until you watch it again. Files saved to a folder you picked, such as a USB drive, are never removed this way.
- **New name on the loading screen.** The logo you see when the app opens now says Nuvio IPTV Extended.
  - "IPTV Extended" fades in under "nuvio", in the colours of the app icon you picked. The logo without the animation has it too.
- **Credit in Settings.** The bottom of Settings now says Made with ❤️ by YankeeRed.
  - The original Nuvio developers are credited in About › Licenses & Attribution. The version number under it comes from the build, so it changes with every update.
- **Lock from Library › Downloaded.** Hold a downloaded movie or show to lock or unlock it, so it stays on your phone after watching. Locked ones have a small lock on their poster.
  - It's the same lock as on the Downloads page. Locking a show also covers episodes you download later. When only some episodes are locked, the line under the poster says how many. Delete is in the same menu and still asks first; a lock doesn't stop you from deleting something yourself.
- **Cloud: fix a wrong title.** If a movie or show in Library › Cloud has the wrong title or none, hold it (or tap Wrong title?) and search for the right one.
  - The choice also applies to Your cloud in source lists, and to other files with the same name you add later. When several torrents share a title you can change only some of them. Match automatically undoes it. It's kept on this phone.
- **Cloud: download a whole season.** Open a show in Library › Cloud, pick a season and tap Download season to save every episode you have to your phone.
  - It uses the files already in your cloud, so nothing is added there. When you have copies in different sizes you choose between the best quality and the smallest files. Episodes already in Downloads are skipped, and ones that failed are started again.
- **Cloud: episodes are grouped.** Open a show in Library › Cloud and pick a season: each episode is one row, with every copy you have of it inside, instead of one long list of files.
  - Copies from different torrents are put together, the best quality first. An episode with one copy plays right away; one with several opens the list to pick from. Files whose name doesn't say which episode they are go under Other files.
- **Your cloud as a source.** When you pick a source for a movie or episode, copies already in your TorBox or Premiumize are listed first, under Your cloud, so you don't add the same show again.
  - Playing or downloading one uses the file you have and adds nothing. Autoplay, next episode and Smart downloads use them too, before another source of the same quality. Shows are matched by what the cloud screen found them to be, or by name; a film needs its year in the name. Turn it off in Settings › Connected Services › Your cloud in source lists.
- **Prefer season packs.** A new switch puts whole seasons before single episodes, so one add to TorBox covers the season. It's off until you turn it on in Settings › Connected Services › Season packs first.
  - It only changes the order among sources of the same quality, also when a source is picked for you. The source list's Filters and Smart downloads' Preferred sources have a Season pack option as well. It goes by the names the source gives, so a pack that doesn't say so isn't recognized.
- Fixed: On Demand on the phone couldn't download its genre list, so sorting movies and shows into genres could be slow or incomplete. Please open On Demand and check that genres fill in.
- Fixed: the private test app on phones didn't show the newest test build after the move to Nuvio Mobile beta.10. It shows up as an update again.
- NuTube downloads now find the video the same way the player does, so kids' videos like Blippi that play but wouldn't download should save. If one still fails, the Downloads page says why, and so does the report. Please try a few videos, long ones too, with the quality on Ask each time and on a set quality.
- Fixed: the Downloads heading no longer breaks in the middle of the word, and a failed download says so instead of sitting under Downloading.
- Trailers have one more way to find their video. Please check that they still play.
- On Demand keeps your saved titles and categories when the provider sends a bad reply (bArKEr).
- Music add-ons now play on the phone's speaker and Bluetooth instead of falling back to YouTube (bArKEr). A song an add-on doesn't have can take up to 6 seconds to start.
- Home's Live TV rows have a switch to hide channel numbers (the row's own options).
- Settings › Downloads has a switch to hide Download in the ⋮ menu on movie and show pages.
- Volume goes up to 200% in the player: swipe or press volume up past 100%. The part above 100% is orange. To test: with both player engines, and that it's back to normal in the next app you open.
- A small floating player: tap its button in the player to keep watching while you browse the app, drag it anywhere, tap it to go back. Leaving the app still uses Android's picture-in-picture. Not for torrents, Usenet, portal or server streams.
- Home's Continue Watching cards show how many episodes are left ("9 EP left").
- Home's Upcoming row lists every upcoming episode in your calendar, soonest first, instead of one per show. It's shown with every sort option; turn it off in Live TV settings › Calendar.
- Library has a Downloaded tab: posters with the year, episode count and size, and filters for type, genre, year and watched.
- After an update the app says whether it installed (Full version only).
- Smart downloads (Settings › Downloads, off by default): saves the next 1 to 5 episodes of the shows you watched last, on Wi-Fi only, up to a file size you choose, and can remove them once watched. To test: turn it on, leave Home open for a minute and check Library › Downloaded.
- Anime enhancement (Settings › Playback › Video, off by default): a 2x upscaler and a line sharpener (Anime4K) for anime in the libmpv player. The line under the title in the player says what's on. To test: an anime episode with each switch, and whether playback stays smooth.
- The floating player takes over the running video instead of opening it again, both ways. To test: open and close it a few times in a film and on a live channel.
- 200% volume is much louder (+18 dB, was +6), with a limiter against crackling.
- The Anime enhancement switches can be turned on with any player engine; anime then plays in libmpv (not HDR).
- Downloading a show: pick a source for each episode, see what you picked, then tap Download all.
- Source lists have a Filters button: quality, language, release type, video type, audio, codec and size. Filters stay on until cleared or the app closes.
- Hold a poster in Library › Downloaded to delete that film, or all downloaded episodes of that show.
- Library › Cloud shows posters: files are matched to their film or show, episodes of a show are grouped, and finishing one marks it watched. A button switches back to the list.
- Library has an Insights page per profile: watching, saved, upcoming, estimated watch time and favourite genres.
- Insights › Add past watches: mark films, whole shows or seasons you saw before Nuvio.
- Sports: with a VPN that ESPN refuses, scores come from a shared copy (up to a few hours old).
- English texts no longer show stray backslashes.
- Smart downloads: choose preferred sources (English dub, dual audio, AV1, quality…), for anime only if you like. The source list's Filters can tell dub from sub too.
- P2P sources: a warning shows before a torrent plays or downloads when no VPN covers it (only Full app covers torrents).
- **Update alerts.** Your phone shows a notification when a new version of Nuvio is ready, even if the app is closed. Tap it to update. You can turn this off in About › Notify about updates.
  - Nuvio checks for a new version about every 3 hours with a background job. Android may delay it to save battery, and force-stopping the app pauses it until you open Nuvio again.
  - Each version is announced once. Versions you chose to skip are not announced.
  - With the VPN in Full app mode, the check waits until the VPN is connected.
- **Clearer release notes.** They now list only what changed in the update, in plain English. Tap Advanced for the full explanation of each change.
  - Before, the list was never emptied after a build, so the oldest notes stayed at the top. Each build now removes the notes it has published.
  - If you skip some updates, the notes of the builds you missed are shown too, newest first.
- The app always opens on Home when it was closed, not on Downloads or the last page. A download notification still opens Downloads.
- Torrent site search: Settings › Connected services › Torrent site search takes the address and API key of Prowlarr, Jackett or a Torznab feed; results show in Search all with Copy magnet link and Add to TorBox.
- Copy magnet link: long-press a torrent source, or a TorBox torrent file in Search all.
- Search › Search all (next to Movies & series): add-ons, cloud files of every kind, Live TV, library and downloads; files that are not videos download with all of Nuvio on its VPN (unless VPN protection is off) and open in another app.
- VPN: a streams + torrents mode, a kill switch for Full app mode, and a switch that blocks torrents without a VPN.
- VPN profiles: Test VPN shows your normal IP, the VPN's IP and country, and says Protected or Not protected.
- VPN profiles: the first file you import is selected for you, choosing a protection without a profile leads to the import, problems are shown in a message, and a configuration can be pasted. A WireGuard file without its private key (Surfshark) asks for it.
- Library › Cloud finds many more posters: long names, later seasons and names in two languages.
- Player: new buttons for portrait, Cast, picture quality, rating and choosing which buttons show and where (the wrench). Anime sharpening is under the sliders button.
- Coming back from the small window to full screen no longer leaves a loading circle.
- Back while a video plays moves it to the small window; back while paused closes it.
- Anime: besides a new episode, you're told when its English dub is out. New-episode alerts now also show while the app is closed.
- Live TV › Add channels from an add-on: lists have a tick box. Ticked ones are added; untick one to remove it.
- Insights keeps its own history of what you watch: when, how long, finished or not, episodes watched and left for every show.
- Source filters, and the add-on picked above the list, stay until you change or clear them, also after closing the app.
- **Lock downloads.** Lock a show, an episode or a film in Downloads and "Remove after watching" leaves it alone.
  - Use the lock button on a show's page in Downloads, or press and hold one download and choose Lock. A small lock shows on what is locked.
  - Only episodes that Smart downloads saved are ever removed by themselves. Films and what you downloaded by hand always stay.
- **Smart downloads over mobile data.** Settings › Downloads › "Download over" chooses between Wi-Fi only (as before) and Wi-Fi and mobile data.
  - This is about Smart downloads. "Only on Wi-Fi" for all downloads still wins when it's on.
- **Download the next episode while you watch.** Pick a percentage under "Download next episode at", and the next episode starts downloading once you've watched that much. Off until you pick one.
  - Choices: 10, 25, 50, 75 or 90 percent. It uses the same file size limit, preferred sources and Wi-Fi choice as Smart downloads, and works even when "Download next episodes" is off.
  - Nuvio checks about once a minute while an episode plays. An episode that's already downloaded isn't downloaded again.
- **Smart downloads work while the app is closed.** New episodes can be waiting for you without opening Nuvio first. Turn it off with "Also while the app is closed".
  - It needs "Download next episodes" to be on. Android runs it about every 6 hours, when the battery isn't low and the phone has space, and may delay it. It follows the shows Home's Continue Watching had when you last opened the app.
  - Sources that are only a torrent are skipped then, because only the open app can start the VPN for them.
- **English dub alerts work with the VPN on.** They used to stay silent while Nuvio's VPN was switched on.
  - In the streams modes the check runs as normal. In Full app mode it waits until the VPN is connected, so nothing goes out unprotected.
- **Tells you when TorBox is done.** Add a torrent to TorBox from Search all, and Nuvio sends a notification when its files are ready. Tap it to download or play them.
  - While Nuvio is open it asks TorBox every 30 seconds, otherwise about every 15 minutes, and only while something is being fetched. It gives up after a week.
  - Without permission for notifications you only see the message inside the app.
- **Sleep timer.** A new button in the player pauses the video after 15 to 90 minutes, or at the end of the episode.
  - It's behind the arrow at the end of the player's buttons; the wrench can move it. It keeps counting in the small player and through the next episodes. "At the end of this episode" also stops the next one from starting by itself.
- **Try next source.** When a source doesn't play, the error screen has a button that tries another one, so you don't have to go back and pick again.
  - It takes the first source you haven't tried that your filters let through, up to 5 per tap, and keeps your place in the video. Torrents that need your phone to share are left out, and it's not there for Live TV or watch parties.
- **Backup file.** Save your watch history and your torrent site setup to a file, and restore them on a new phone. It's in Insights › History, and in Settings › Advanced.
  - Restoring adds to what is there; nothing is deleted or doubled. API keys are only put in the file if you turn that on, so keep such a file private. It's done by hand, not automatically.
- **Read the update notes again.** About › What's new shows what changed in the version you have.
  - The notes are kept when you download an update in the app. Otherwise they come from GitHub, where notes of builds older than a week are deleted.
